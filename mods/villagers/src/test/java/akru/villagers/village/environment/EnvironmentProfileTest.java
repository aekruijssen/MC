package akru.villagers.village.environment;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.economy.Good;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class EnvironmentProfileTest {
	/** {@code n} columns of one kind of land. */
	static List<Sample> land(int n, String biome, float t, float rain, Surface surface, double treeShare, int height) {
		List<Sample> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			out.add(Sample.of(biome, t, rain, surface, i < n * treeShare, height + (i % 3)));
		}
		return out;
	}

	public static EnvironmentProfile plains() {
		List<Sample> s = land(90, "minecraft:plains", 0.8f, 0.4f, Surface.GRASS, 0.05, 64);
		s.replaceAll(x -> x.withAnimals(Set.of("minecraft:sheep", "minecraft:cow")));
		s.addAll(land(10, "minecraft:river", 0.5f, 0.5f, Surface.WATER, 0, 62).stream().map(x -> x.withWater(false, true, false)).toList());
		return EnvironmentProfile.compute(s, Map.of("coal", 8, "iron", 3), 2000);
	}

	public static EnvironmentProfile desert() {
		return EnvironmentProfile.compute(land(100, "minecraft:desert", 2.0f, 0f, Surface.SAND, 0, 70), Map.of("iron", 1), 2000);
	}

	public static EnvironmentProfile snowyTaiga() {
		List<Sample> s = land(80, "minecraft:snowy_taiga", -0.5f, 0.4f, Surface.SNOW, 0.6, 72);
		s.addAll(land(20, "minecraft:frozen_ocean", 0f, 0.5f, Surface.ICE, 0, 62).stream().map(x -> x.withWater(true, false, false)).toList());
		return EnvironmentProfile.compute(s, Map.of(), 2000);
	}

	@Test
	void climatesComeFromTemperatureAndRain() {
		assertEquals(Climate.TEMPERATE, Climate.classify(0.8f, 0.4f));
		assertEquals(Climate.ARID, Climate.classify(2.0f, 0f));
		assertEquals(Climate.TROPICAL, Climate.classify(0.95f, 0.9f));
		assertEquals(Climate.COLD, Climate.classify(0.25f, 0.8f));
		assertEquals(Climate.FROZEN, Climate.classify(-0.5f, 0.4f));
	}

	@Test
	void plainsByARiverAreGoodFarmland() {
		EnvironmentProfile e = plains();
		assertEquals(Climate.TEMPERATE, e.climate);
		assertEquals(WaterAccess.RIVER, e.water);
		assertTrue(e.fertility > 0.6f, "fertile: " + e.fertility);
		assertTrue(e.pasture > 0.5f);
		assertTrue(e.crops.contains("wheat"));
		assertTrue(e.hazards.contains(Hazard.FLOOD));
		assertFalse(e.hazards.contains(Hazard.DROUGHT));
		assertEquals(0.9f, e.biomes.get("minecraft:plains"), 0.01f);
		assertTrue(e.ores.containsKey("coal"));
		assertTrue(e.animals.containsKey("minecraft:sheep"));
	}

	@Test
	void desertsAreDryAndBare() {
		EnvironmentProfile e = desert();
		assertEquals(Climate.ARID, e.climate);
		assertEquals(WaterAccess.NONE, e.water);
		assertTrue(e.fertility < 0.1f);
		assertTrue(e.forest < 0.05f);
		assertTrue(e.hazards.contains(Hazard.DROUGHT));
		assertTrue(e.abundance(Good.WOOD) < 0.1f);
		assertTrue(plains().abundance(Good.GRAIN) > e.abundance(Good.GRAIN) * 3);
	}

	@Test
	void snowyCoastsFishAndFreeze() {
		EnvironmentProfile e = snowyTaiga();
		assertEquals(Climate.FROZEN, e.climate);
		assertEquals(WaterAccess.COAST, e.water);
		assertTrue(e.fish > 0.5f);
		assertTrue(e.forest > 0.8f);
		assertTrue(e.hazards.containsAll(List.of(Hazard.HARSH_WINTER, Hazard.STORMS)));
		assertTrue(e.climate.growth(Season.WINTER) < 0.2f);
		assertEquals(1f, e.climate.cold(Season.WINTER));
	}

	@Test
	void yieldsAreNeverZeroAndFollowTheSeasons() {
		EnvironmentProfile e = plains();
		for (Good g : Good.values()) {
			for (Season s : Season.values()) {
				assertTrue(e.yield(g, s) >= 0, g + " " + s);
			}
			float a = e.abundance(g);
			assertTrue(a >= 0 && a <= 1, g.name());
		}
		assertTrue(e.yield(Good.GRAIN, Season.FALL) > e.yield(Good.GRAIN, Season.WINTER) * 3, "harvest beats winter");
		assertTrue(desert().yield(Good.WOOD, Season.SUMMER) > 0, "even a desert has a little wood");
	}

	@Test
	void noSamplesMeansDefaults() {
		EnvironmentProfile e = EnvironmentProfile.compute(List.of(), Map.of(), 0);
		assertEquals(0, e.samples);
		assertEquals(Climate.TEMPERATE, e.climate);
	}

	@Test
	void hillsAreRugged() {
		List<Sample> s = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			s.add(Sample.of("minecraft:windswept_hills", 0.2f, 0.3f, Surface.STONE, false, 60 + (i % 10) * 6).withMountain(true));
		}
		EnvironmentProfile e = EnvironmentProfile.compute(s, Map.of(), 1000);
		assertTrue(e.ruggedness > 0.6f);
		assertTrue(e.stone > 0.8f);
		assertTrue(e.hazards.contains(Hazard.MOUNTAIN_FALLS));
		assertTrue(e.describe().contains("hilly"));
	}
}
