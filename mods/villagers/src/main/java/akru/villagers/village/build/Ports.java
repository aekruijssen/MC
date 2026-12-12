package akru.villagers.village.build;

import akru.villagers.village.economy.Good;
import akru.villagers.village.economy.StoreDisplay;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ports: when a village that already has a dock outgrows it, and what a cargo ship carries in its
 * hold. Pure logic; {@code akru.villagers.world.PortLife} puts it in the world.
 */
public final class Ports {
	/** People a village needs before it builds a port. */
	public static final int MIN_POPULATION = 14;
	/** Known sea routes it needs. */
	public static final int MIN_SEA_ROUTES = 2;
	/** How keen on trade it has to be. */
	public static final float MIN_TRADE = 50;
	/** The most a ship's hold carries at once, in items. */
	public static final int HOLD_CAP = 128;
	/** What one boat brings in, at most, of one good. */
	public static final int LOAD = 16;

	private Ports() {
	}

	/** True if a village should build a port: it has a dock, trades by sea and is big enough. */
	public static boolean wanted(int population, boolean hasDock, boolean hasPort, int seaRoutes, float trade) {
		return hasDock && !hasPort && population >= MIN_POPULATION && seaRoutes >= MIN_SEA_ROUTES && trade >= MIN_TRADE;
	}

	/** Where a point on a port's plan lands once the port is turned to face {@code facing}, relative to its corner. */
	public static int[] at(String facing, int px, int pz) {
		return SiteFinder.rotate(px, pz, facing, BuildingKind.PORT.width(), BuildingKind.PORT.depth());
	}

	/**
	 * What a boat in from another village brings for the hold: a load of each of the two goods that
	 * village has most of (and at least a little of), as items.
	 */
	public static Map<String, Integer> cargo(Map<Good, Double> stock) {
		List<Map.Entry<Good, Double>> most = new ArrayList<>(stock.entrySet());
		// (tools and arms go by the trader's own pack, not loose in the hold)
		most.removeIf(e -> e.getValue() < 8 || e.getKey() == Good.TOOLS || e.getKey() == Good.ARMS || StoreDisplay.items(e.getKey()).isEmpty());
		most.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
		Map<String, Integer> out = new LinkedHashMap<>();
		for (int i = 0; i < Math.min(2, most.size()); i++) {
			Map.Entry<Good, Double> e = most.get(i);
			out.put(StoreDisplay.items(e.getKey()).get(0), (int) Math.min(LOAD, Math.max(1, e.getValue() / 4)));
		}
		return out;
	}

	/** The cargo, cut down so the hold (now holding {@code held} items) doesn't go over {@link #HOLD_CAP}. */
	public static Map<String, Integer> fit(Map<String, Integer> cargo, int held) {
		int room = Math.max(0, HOLD_CAP - held);
		Map<String, Integer> out = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> e : cargo.entrySet()) {
			int n = Math.min(room, e.getValue());
			if (n > 0) {
				out.put(e.getKey(), n);
				room -= n;
			}
		}
		return out;
	}

	/** What a boat setting out takes from the hold: up to a load of each of the two things there's most of. */
	public static Map<String, Integer> outgoing(Map<String, Integer> hold) {
		List<Map.Entry<String, Integer>> most = new ArrayList<>(hold.entrySet());
		most.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		Map<String, Integer> out = new LinkedHashMap<>();
		for (int i = 0; i < Math.min(2, most.size()); i++) {
			out.put(most.get(i).getKey(), Math.min(LOAD, most.get(i).getValue()));
		}
		return out;
	}
}
