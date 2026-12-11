package akru.villagers.village.build;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Something the village has decided to build: what, why, what it costs, and how far along it is.
 * Materials come out of the village stores as they're available; then the work takes a number of
 * days, faster with more hands and a higher Building policy. Pure logic, saved with the village.
 */
public final class Project {
	public BuildingKind kind;
	public String why = "";
	public String started = "";
	/** Good -> how much is still needed. */
	public Map<Good, Double> needs = new LinkedHashMap<>();
	public double emeralds;
	/** Work done and needed, in worker-days. */
	public double work;
	public double workNeeded;
	/** Times no free land was found when it was ready. */
	public int failedSites;
	/** Key of the establishment this is the building for, if any. */
	@Nullable
	public String establishment;
	/** What a crop farm is to grow. */
	@org.jetbrains.annotations.Nullable
	public String crop;

	public static final int MAX_FAILED_SITES = 3;

	public static Project of(BuildingKind kind, String why, String date) {
		Project p = new Project();
		p.kind = kind;
		p.why = why;
		p.started = date;
		switch (kind) {
			case HOUSE -> {
				p.needs.put(Good.WOOD, 40.0);
				p.needs.put(Good.STONE, 20.0);
				p.needs.put(Good.WOOL, 3.0);
				p.emeralds = 4;
				p.workNeeded = 24;
			}
			case WATCHTOWER -> {
				p.needs.put(Good.WOOD, 30.0);
				p.needs.put(Good.STONE, 10.0);
				p.emeralds = 3;
				p.workNeeded = 18;
			}
			case DOCK -> {
				p.needs.put(Good.WOOD, 45.0);
				p.needs.put(Good.STONE, 5.0);
				p.emeralds = 4;
				p.workNeeded = 20;
			}
			case MARKET_STALL -> {
				p.needs.put(Good.WOOD, 15.0);
				p.needs.put(Good.WOOL, 6.0);
				p.emeralds = 2;
				p.workNeeded = 8;
			}
			case WELL -> {
				p.needs.put(Good.STONE, 20.0);
				p.needs.put(Good.WOOD, 6.0);
				p.emeralds = 1;
				p.workNeeded = 6;
			}
			case SHRINE, HEALER -> {
				p.needs.put(Good.WOOD, 30.0);
				p.needs.put(Good.STONE, 15.0);
				p.emeralds = 3;
				p.workNeeded = 16;
			}
			case TAVERN -> {
				p.needs.put(Good.WOOD, 50.0);
				p.needs.put(Good.STONE, 25.0);
				p.needs.put(Good.WOOL, 4.0);
				p.emeralds = 5;
				p.workNeeded = 28;
			}
			case PLAZA -> {
				p.needs.put(Good.STONE, 40.0);
				p.needs.put(Good.WOOD, 6.0);
				p.emeralds = 2;
				p.workNeeded = 14;
			}
			case CROP_FARM, ORCHARD -> {
				p.needs.put(Good.WOOD, 14.0);
				p.needs.put(Good.TOOLS, 1.0);
				p.emeralds = 1;
				p.workNeeded = 8;
			}
			case BEE_FARM -> {
				p.needs.put(Good.WOOD, 16.0);
				p.emeralds = 2;
				p.workNeeded = 6;
			}
			case COW_FARM, SHEEP_FARM, POULTRY_FARM -> {
				p.needs.put(Good.WOOD, 24.0);
				p.needs.put(Good.GRAIN, 10.0);
				p.emeralds = 3;
				p.workNeeded = 10;
			}
			case PORT -> {
				p.needs.put(Good.WOOD, 140.0);
				p.needs.put(Good.STONE, 30.0);
				p.needs.put(Good.WOOL, 16.0);
				p.emeralds = 12;
				p.workNeeded = 60;
			}
			case FISH_FARM -> {
				p.needs.put(Good.WOOD, 14.0);
				p.needs.put(Good.STONE, 8.0);
				p.emeralds = 2;
				p.workNeeded = 10;
			}
			case GARDEN -> {
				p.needs.put(Good.STONE, 6.0);
				p.needs.put(Good.WOOD, 4.0);
				p.emeralds = 0;
				p.workNeeded = 4;
			}
						case SCHOOL, LIBRARY, WORKSHOP -> {
				p.needs.put(Good.WOOD, 40.0);
				p.needs.put(Good.STONE, 25.0);
				p.emeralds = 4;
				p.workNeeded = 22;
			}
			default -> {
				p.needs.put(Good.WOOD, 30.0);
				p.needs.put(Good.STONE, 30.0);
				p.emeralds = 5;
				p.workNeeded = 30;
			}
		}
		return p;
	}

	public boolean supplied() {
		return emeralds <= 1e-9 && needs.values().stream().allMatch(v -> v <= 1e-9);
	}

	public boolean ready() {
		return supplied() && work >= workNeeded;
	}

	/** 0..1 overall: half for gathering materials, half for the work. */
	public double progress() {
		double total = 0;
		double left = 0;
		Project fresh = of(kind, why, started);
		for (Map.Entry<Good, Double> e : fresh.needs.entrySet()) {
			total += e.getValue();
			left += needs.getOrDefault(e.getKey(), 0.0);
		}
		double materials = total <= 0 ? 1 : 1 - left / total;
		double labour = workNeeded <= 0 ? 1 : Math.min(1, work / workNeeded);
		return materials * 0.5 + labour * 0.5;
	}

	/**
	 * One day: take what's needed from the stores (at most a share of each so daily life isn't
	 * starved), then, once everything is in, put in the day's work.
	 *
	 * @param builders how many grown villagers can lend a hand
	 * @param building the Building policy, 0..100
	 */
	public void day(Economy e, int builders, float building) {
		for (Map.Entry<Good, Double> n : needs.entrySet()) {
			if (n.getValue() > 1e-9) {
				double take = e.take(n.getKey(), Math.min(n.getValue(), e.stock(n.getKey()) * 0.5));
				n.setValue(n.getValue() - take);
			}
		}
		if (emeralds > 1e-9) {
			double pay = Math.min(emeralds, e.treasury * 0.5);
			e.treasury -= pay;
			emeralds -= pay;
		}
		if (supplied()) {
			work += Math.min(4, builders * 0.25) * (0.5 + building / 100.0);
		}
	}

	/** Gives back what was gathered, when a project is abandoned. */
	public void refund(Economy e) {
		Project fresh = of(kind, why, started);
		for (Map.Entry<Good, Double> n : fresh.needs.entrySet()) {
			e.add(n.getKey(), n.getValue() - needs.getOrDefault(n.getKey(), 0.0));
		}
		e.treasury += fresh.emeralds - emeralds;
	}

	/**
	 * What the village should build next, if anything, and why.
	 *
	 * @param freeBeds      beds nobody sleeps in
	 * @param foodDays      days of food in store
	 * @param daysSinceRaid days since monsters last killed someone
	 * @param hasWatchtower an open watchtower already stands
	 * @param stalls        market stalls already built
	 */
	@Nullable
	public static Map.Entry<BuildingKind, String> choose(int population, int freeBeds, double foodDays, int daysSinceRaid, float defence,
			boolean hasWatchtower, float trade, int stalls, float building) {
		return choose(population, freeBeds, foodDays, daysSinceRaid, defence, hasWatchtower, trade, stalls, building, false, 0, false);
	}

	/**
	 * As above, for a village that may be on the water.
	 *
	 * @param shore     the village is on the coast or a river, so it could have a dock
	 * @param seaRoutes known routes from here to other villages that go by sea
	 * @param hasDock   it already has one
	 */
	@Nullable
	public static Map.Entry<BuildingKind, String> choose(int population, int freeBeds, double foodDays, int daysSinceRaid, float defence,
			boolean hasWatchtower, float trade, int stalls, float building, boolean shore, int seaRoutes, boolean hasDock) {
		return choose(population, freeBeds, foodDays, daysSinceRaid, defence, hasWatchtower, trade, stalls, building, shore, seaRoutes, hasDock, false);
	}

	/** As above, for a village that may already have outgrown its dock ({@code hasPort}: it has a port too). */
	@Nullable
	public static Map.Entry<BuildingKind, String> choose(int population, int freeBeds, double foodDays, int daysSinceRaid, float defence,
			boolean hasWatchtower, float trade, int stalls, float building, boolean shore, int seaRoutes, boolean hasDock, boolean hasPort) {
		if (daysSinceRaid < 90 && !hasWatchtower) {
			return Map.entry(BuildingKind.WATCHTOWER, "to watch for monsters after the attack");
		}
		if (defence >= 75 && !hasWatchtower && population >= 6) {
			return Map.entry(BuildingKind.WATCHTOWER, "for the village's defence");
		}
		if (freeBeds <= 0 && foodDays >= 10 && building >= 40 && population < 60) {
			return Map.entry(BuildingKind.HOUSE, "because every bed was taken");
		}
		if (shore && !hasDock && population >= 6) {
			if (seaRoutes > 0 && trade >= 40) {
				return Map.entry(BuildingKind.DOCK, "for the boats that trade by sea");
			}
			if (foodDays < 20 && building >= 40) {
				return Map.entry(BuildingKind.DOCK, "so the fishermen could land more fish");
			}
		}
		if (Ports.wanted(population, hasDock, hasPort, seaRoutes, trade) && foodDays >= 10 && building >= 30) {
			return Map.entry(BuildingKind.PORT, "so the big ships could come in to trade");
		}
		if (trade >= 60 && population >= 8 && stalls < Math.min(3, population / 8)) {
			return Map.entry(BuildingKind.MARKET_STALL, "for the village's trade");
		}
		return null;
	}

	/** The kinds of civic building the village builds as projects (not the starter ones). */
	public static final List<BuildingKind> PROJECTS = List.of(BuildingKind.HOUSE, BuildingKind.WATCHTOWER, BuildingKind.MARKET_STALL, BuildingKind.DOCK,
			BuildingKind.PORT);
}
