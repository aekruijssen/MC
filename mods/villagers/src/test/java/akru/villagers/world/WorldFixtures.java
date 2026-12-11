package akru.villagers.world;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiFunction;

/** Made-up land and villages for the world tests. */
public final class WorldFixtures {
	private WorldFixtures() {
	}

	/** Land as a function of x, z: what's there and how high. */
	public interface Land extends BiFunction<Integer, Integer, TravelCost.Step> {
	}

	public static final Land FLAT = (x, z) -> new TravelCost.Step(Terrain.PLAIN, 70);

	/**
	 * The harness map: a river valley in the west (the river runs along z = 0), a mountain ridge
	 * between x = 950 and 1250, plains in the east, the sea from x = 2150 to 2700, and an island
	 * beyond.
	 */
	public static final Land MAP = (x, z) -> {
		if (x >= 2150 && x < 2700) {
			return new TravelCost.Step(Terrain.OCEAN, 40);
		}
		if (x >= 950 && x < 1250) {
			return new TravelCost.Step(Terrain.MOUNTAIN, 150 + (int) (25 * Math.sin(x / 40.0)) + (int) (20 * Math.cos(z / 50.0)));
		}
		if (x < 950 && Math.abs(z) <= 24) {
			return new TravelCost.Step(Terrain.RIVER, 62);
		}
		if (x >= 2700) {
			return new TravelCost.Step(Terrain.FOREST, 70);
		}
		return new TravelCost.Step(x < 950 ? Terrain.PLAIN : Terrain.DESERT, 68 + (int) (2 * Math.sin(z / 30.0)));
	};

	public static WorldState.Node node(int id, int x, int z, boolean coastal) {
		WorldState.Node n = new WorldState.Node();
		n.village = id;
		n.x = x;
		n.z = z;
		n.coastal = coastal;
		return n;
	}

	/** Samples the land along the straight way, as {@link TerrainProbe} does in the game. */
	public static void survey(Land land, WorldState.Node from, WorldState.Node to, Edge e) {
		double d = Math.hypot(to.x - from.x, to.z - from.z);
		int n = (int) Math.max(1, Math.min(TerrainProbe.MAX_SAMPLES, Math.round(d / TerrainProbe.STEP)));
		List<TravelCost.Step> steps = new ArrayList<>();
		for (int i = 1; i <= n; i++) {
			double t = i / (double) (n + 1);
			steps.add(land.apply((int) Math.round(from.x + (to.x - from.x) * t), (int) Math.round(from.z + (to.z - from.z) * t)));
		}
		TravelCost.apply(e, steps, d, from.boats() && to.boats(), (from.harbour ? 1 : 0) + (to.harbour ? 1 : 0));
	}

	public static void add(WorldState w, Land land, WorldState.Node n) {
		WorldSim.addNode(w, n, "1Sp1", (other, e) -> survey(land, n, other, e));
	}

	/** A site whose values sit around {@code base} with a little personal variation. */
	public static Site site(int id, String name, String culture, String faith, Map<CultureValue, Float> base, Random r) {
		Site s = new Site(id, name);
		s.culture = culture;
		s.faith = faith;
		for (CultureValue v : CultureValue.values()) {
			s.customs.setValue(v, base.getOrDefault(v, 0.5f) + (float) r.nextGaussian() * 0.05f);
		}
		s.customs.outsiders = 0.5f;
		s.population = 20;
		s.economy = Economy.starting(20, 0.6);
		return s;
	}

	/** An economy rich in one good and short of another. */
	public static Economy economy(Good plenty, Good short_) {
		Economy e = Economy.starting(20, 0.6);
		for (Good g : Good.values()) {
			e.prices.put(g, 1.0);
			e.demand.put(g, 1.0);
		}
		e.add(plenty, 200);
		e.prices.put(plenty, 0.5);
		e.take(short_, 1000);
		e.prices.put(short_, 2.5);
		e.treasury = 200;
		return e;
	}
}
