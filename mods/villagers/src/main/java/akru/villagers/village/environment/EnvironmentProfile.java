package akru.villagers.village.environment;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.economy.Good;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the land around a village offers and threatens: climate, water, woods, soil, pasture, fish,
 * stone and ores, the animals that live there, which crops grow, and its hazards. Computed from
 * {@link Sample}s and an ore count, so it can be tested without a world. Plain data, saved as JSON.
 */
public final class EnvironmentProfile {
	public Climate climate = Climate.TEMPERATE;
	public float temperature = 0.8f;
	public float rainfall = 0.4f;
	public WaterAccess water = WaterAccess.NONE;
	/** 0..1 each. */
	public float forest;
	public float fertility;
	public float pasture;
	public float fish;
	public float stone;
	public float ore;
	public float ruggedness;
	public int elevation = 64;
	/** Biome id -> share of the land (largest first). */
	public Map<String, Float> biomes = new LinkedHashMap<>();
	/** Creature id -> share of the land where it lives (largest first). */
	public Map<String, Float> animals = new LinkedHashMap<>();
	/** Ore name -> blocks found per thousand scanned. */
	public Map<String, Float> ores = new TreeMap<>();
	public List<String> crops = new ArrayList<>();
	public List<Hazard> hazards = new ArrayList<>();
	/** How many columns the profile was taken from (0 = never surveyed, defaults in use). */
	public int samples;

	/**
	 * @param ores       ore name (iron, coal, copper, gold, ...) -> blocks found
	 * @param oreScanned how many blocks were scanned for ores
	 */
	public static EnvironmentProfile compute(List<Sample> samples, Map<String, Integer> ores, int oreScanned) {
		EnvironmentProfile e = new EnvironmentProfile();
		int n = samples.size();
		e.samples = n;
		if (n == 0) {
			return e;
		}
		float t = 0;
		float r = 0;
		double h = 0;
		int[] surfaces = new int[Surface.values().length];
		int trees = 0;
		int ocean = 0;
		int river = 0;
		int mountain = 0;
		Map<String, Integer> biomeCount = new TreeMap<>();
		Map<String, Integer> animalCount = new TreeMap<>();
		for (Sample s : samples) {
			t += s.temperature();
			r += s.rainfall();
			h += s.height();
			surfaces[s.surface().ordinal()]++;
			trees += s.tree() ? 1 : 0;
			ocean += s.ocean() || s.beach() ? 1 : 0;
			river += s.river() ? 1 : 0;
			mountain += s.mountain() ? 1 : 0;
			biomeCount.merge(s.biome(), 1, Integer::sum);
			for (String a : s.animals()) {
				animalCount.merge(a, 1, Integer::sum);
			}
		}
		e.temperature = t / n;
		e.rainfall = r / n;
		e.elevation = (int) Math.round(h / n);
		double var = 0;
		for (Sample s : samples) {
			var += Math.pow(s.height() - h / n, 2);
		}
		e.ruggedness = clamp((float) Math.sqrt(var / n) / 12f);
		e.climate = Climate.classify(e.temperature, e.rainfall);
		e.biomes = shares(biomeCount, n);
		e.animals = shares(animalCount, n);

		float waterShare = share(surfaces, n, Surface.WATER) + share(surfaces, n, Surface.ICE);
		e.water = ocean > 0 ? WaterAccess.COAST : river > 0 ? WaterAccess.RIVER : waterShare > 0.02f ? WaterAccess.LAKE : WaterAccess.NONE;
		e.forest = clamp(trees / (float) n * 2.5f);
		float land = Math.max(1, n - surfaces[Surface.WATER.ordinal()]);
		float soil = (surfaces[Surface.GRASS.ordinal()] + surfaces[Surface.DIRT.ordinal()] * 0.7f) / land;
		float warmth = switch (e.climate) {
			case FROZEN -> 0.15f;
			case COLD -> 0.6f;
			case ARID -> 0.45f;
			default -> 1f;
		};
		float wet = clamp(0.35f + e.rainfall) + (e.water == WaterAccess.RIVER ? 0.2f : e.water != WaterAccess.NONE ? 0.1f : 0f);
		e.fertility = clamp(soil * warmth * Math.min(1f, wet));
		e.pasture = clamp(surfaces[Surface.GRASS.ordinal()] / land * (e.climate == Climate.FROZEN ? 0.4f : 1f) * (1f - e.forest * 0.3f)
				+ (animalCount.containsKey("minecraft:sheep") || animalCount.containsKey("minecraft:cow") ? 0.15f : 0f));
		e.fish = clamp(waterShare * 2f + (e.water == WaterAccess.COAST ? 0.45f : e.water == WaterAccess.RIVER ? 0.35f : e.water == WaterAccess.LAKE ? 0.15f : 0f));
		e.stone = clamp(0.15f + share(surfaces, n, Surface.STONE) * 2f + mountain / (float) n * 0.5f + e.ruggedness * 0.3f);

		int found = 0;
		for (Map.Entry<String, Integer> o : ores.entrySet()) {
			if (o.getValue() > 0) {
				e.ores.put(o.getKey(), oreScanned == 0 ? 0 : Math.round(o.getValue() * 10000f / oreScanned) / 10f);
				found += o.getValue();
			}
		}
		// about 8 ore blocks per thousand near the surface is rich
		e.ore = oreScanned == 0 ? 0.2f : clamp(found * 1000f / oreScanned / 8f);

		e.crops = crops(e);
		e.hazards = hazards(e);
		return e;
	}

	static List<String> crops(EnvironmentProfile e) {
		List<String> c = new ArrayList<>();
		boolean wet = e.water != WaterAccess.NONE;
		switch (e.climate) {
			case FROZEN -> {
				c.add("potatoes");
				c.add("sweet berries");
			}
			case COLD -> {
				c.add("potatoes");
				c.add("beetroot");
				c.add("wheat");
				c.add("sweet berries");
			}
			case TEMPERATE -> {
				c.add("wheat");
				c.add("carrots");
				c.add("potatoes");
				c.add("beetroot");
				c.add("pumpkins");
				if (e.forest > 0.2f) {
					c.add("apples");
				}
			}
			case TROPICAL -> {
				c.add("melons");
				c.add("cocoa");
				c.add("wheat");
				c.add("pumpkins");
			}
			case ARID -> {
				c.add("wheat");
				if (wet) {
					c.add("melons");
				}
			}
		}
		if (wet && e.climate != Climate.FROZEN) {
			c.add("sugar cane");
		}
		return c;
	}

	static List<Hazard> hazards(EnvironmentProfile e) {
		List<Hazard> h = new ArrayList<>();
		if (e.water == WaterAccess.RIVER || e.water == WaterAccess.COAST) {
			h.add(Hazard.FLOOD);
		}
		if (e.climate == Climate.ARID || e.rainfall < 0.2f) {
			h.add(Hazard.DROUGHT);
		}
		if (e.climate == Climate.FROZEN || e.climate == Climate.COLD) {
			h.add(Hazard.HARSH_WINTER);
		}
		if ((e.climate == Climate.ARID || e.rainfall < 0.2f) && (e.forest > 0.1f || e.pasture > 0.3f)) {
			h.add(Hazard.WILDFIRE);
		}
		if (e.water == WaterAccess.COAST) {
			h.add(Hazard.STORMS);
		}
		if (e.ruggedness > 0.6f) {
			h.add(Hazard.MOUNTAIN_FALLS);
		}
		h.add(Hazard.NIGHT_RAIDERS);
		return h;
	}

	/** 0..1: how plentiful the raw material for a good is here. Goods made from other goods return 1. */
	public float abundance(Good g) {
		return switch (g) {
			case GRAIN -> clamp(fertility * (crops.contains("wheat") ? 1f : 0.6f));
			case PRODUCE -> clamp(fertility * 0.8f + (climate == Climate.TROPICAL ? 0.15f : 0f) + (crops.contains("apples") ? 0.1f : 0f));
			case MEAT -> pasture;
			case FISH -> fish;
			case WOOD -> clamp(forest * 1.2f + 0.05f);
			case STONE -> stone;
			case ORE -> ore;
			case WOOL -> clamp(pasture * (animals.containsKey("minecraft:sheep") ? 1f : 0.5f));
			case LEATHER -> clamp(pasture * (animals.containsKey("minecraft:cow") || animals.containsKey("minecraft:rabbit") ? 1f : 0.6f));
			case HERBS -> clamp((fertility + forest) / 2f + 0.1f);
			case PAPER -> crops.contains("sugar cane") ? 1f : 0.3f;
			default -> 1f;
		};
	}

	/** Multiplier on a day's work gathering or growing a good: never quite zero, so a village can always scrape by. */
	public float yield(Good g, Season season) {
		float y = 0.1f + 1.1f * abundance(g);
		if (g == Good.GRAIN || g == Good.PRODUCE) {
			// village farms are tilled and watered, so even poor land gives something; good land gives much more
			y = (0.6f + 0.6f * abundance(g)) * climate.growth(season);
		} else if (g == Good.HERBS) {
			y *= climate.growth(season);
		} else if (g == Good.FISH && season == Season.WINTER && (climate == Climate.FROZEN || climate == Climate.COLD)) {
			y *= 0.4f;
		} else if (g == Good.WOOD && season == Season.WINTER) {
			y *= 0.8f;
		}
		return y;
	}

	public String describe() {
		StringBuilder b = new StringBuilder(climate.displayName());
		if (forest > 0.5f) {
			b.append(", wooded");
		} else if (forest < 0.1f) {
			b.append(", open");
		}
		if (fertility > 0.6f) {
			b.append(", rich soil");
		} else if (fertility < 0.25f) {
			b.append(", poor soil");
		}
		if (water != WaterAccess.NONE) {
			b.append(", ").append(switch (water) {
				case COAST -> "by the sea";
				case RIVER -> "on a river";
				default -> "with ponds";
			});
		}
		if (ruggedness > 0.5f) {
			b.append(", hilly");
		}
		return b.toString();
	}

	private static float share(int[] surfaces, int n, Surface s) {
		return surfaces[s.ordinal()] / (float) n;
	}

	private static Map<String, Float> shares(Map<String, Integer> counts, int n) {
		Map<String, Float> out = new LinkedHashMap<>();
		counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
				.forEach(en -> out.put(en.getKey(), Math.round(en.getValue() * 100f / n) / 100f));
		return out;
	}

	static float clamp(float v) {
		return Math.max(0f, Math.min(1f, v));
	}
}
