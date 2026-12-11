package akru.villagers.world;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The effort of travelling between two villages, from terrain sampled along the way. Pure. Flat land
 * is cheap, forests and swamps slower, mountains (and steep climbs) expensive; rivers are highways
 * along their course but slow to cross; open sea stops land travel, unless both ends are on the
 * coast, when they can go by boat.
 */
public final class TravelCost {
	/** One sample along the way: what's there and how high the ground is. */
	public record Step(Terrain terrain, int height) {
	}

	/** Sea routes cost this per block, plus {@link #SEA_PORT} for setting out. */
	public static final double SEA_PER_BLOCK = 0.9;
	public static final double SEA_PORT = 200;
	/** More open sea than this (as a share of the way) and there's no land route. */
	public static final double MAX_WATER_SHARE = 0.12;
	/** Each end of a sea route with a dock makes the voyage this much cheaper. */
	public static final double HARBOUR = 0.8;

	private TravelCost() {
	}

	/**
	 * Fills in the edge's cost, passability, route and shares.
	 *
	 * @param steps       samples from one village to the other, evenly spaced
	 * @param bothCoastal both villages are on the coast (so they have boats)
	 */
	public static void apply(Edge e, List<Step> steps, double distance, boolean bothCoastal) {
		apply(e, steps, distance, bothCoastal, 0);
	}

	/** As above, where {@code harbours} of the two ends (0..2) have a dock. */
	public static void apply(Edge e, List<Step> steps, double distance, boolean bothCoastal, int harbours) {
		e.distance = distance;
		int n = steps.size();
		if (n == 0) {
			e.cost = distance;
			e.passable = true;
			e.route = "overland";
			return;
		}
		double per = distance / n;
		double cost = 0;
		int ocean = 0;
		int longestSea = 0;
		int run = 0;
		Map<Terrain, Integer> counts = new EnumMap<>(Terrain.class);
		Terrain prev = null;
		for (int i = 0; i < n; i++) {
			Step s = steps.get(i);
			counts.merge(s.terrain(), 1, Integer::sum);
			if (s.terrain() == Terrain.OCEAN) {
				ocean++;
				run++;
				longestSea = Math.max(longestSea, run);
				cost += per * 4; // wading, swimming or a ferry across a narrow strait
			} else {
				run = 0;
				double c = s.terrain().cost();
				if (s.terrain() == Terrain.RIVER && prev != Terrain.RIVER && (i + 1 >= n || steps.get(i + 1).terrain() != Terrain.RIVER)) {
					c = 1.8; // a crossing, not a journey along it
				}
				cost += per * c;
			}
			if (i > 0) {
				int climb = Math.abs(s.height() - steps.get(i - 1).height());
				cost += climb * 6;
			}
			prev = s.terrain();
		}
		e.mountain = share(counts, Terrain.MOUNTAIN, n);
		e.forest = share(counts, Terrain.FOREST, n) + share(counts, Terrain.SWAMP, n);
		e.water = share(counts, Terrain.OCEAN, n);
		e.river = share(counts, Terrain.RIVER, n);
		boolean landRoute = ocean / (double) n <= MAX_WATER_SHARE && longestSea <= 2;
		double sea = sea(distance, harbours);
		if (bothCoastal && (!landRoute || sea < cost)) {
			e.cost = sea;
			e.passable = true;
			e.route = "by sea";
		} else {
			e.cost = cost;
			e.passable = landRoute;
			e.route = !landRoute ? "cut off by the sea" : describe(e);
		}
		e.cost = Math.round(e.cost);
	}

	/** What a voyage of this length costs, with this many docks at its ends. */
	public static double sea(double distance, int harbours) {
		return (distance * SEA_PER_BLOCK + SEA_PORT) * Math.pow(HARBOUR, harbours);
	}

	static String describe(Edge e) {
		if (e.mountain > 0.15f) {
			return "over the mountains";
		}
		if (e.river > 0.4f) {
			return "along the river";
		}
		if (e.forest > 0.4f) {
			return "through the forest";
		}
		return "overland";
	}

	private static float share(Map<Terrain, Integer> counts, Terrain t, int n) {
		return counts.getOrDefault(t, 0) / (float) n;
	}
}
