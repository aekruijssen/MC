package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A village that's doing well does its buildings up, one at a time: flowers along the front, then
 * a canopy over the door. Which building is next, and what it costs. Pure.
 */
public final class Upgrades {
	public static final int MAX_LEVEL = 2;
	/** Emeralds from the treasury for each level. */
	public static final double[] COST = {0, 20, 45};
	/** The village keeps at least this much in the treasury besides. */
	public static final double RESERVE = 30;
	/** And this many days of food. */
	public static final double FOOD_DAYS = 6;

	private Upgrades() {
	}

	/** The kinds that can be done up: the houses and halls. */
	public static boolean upgradable(BuildingKind k) {
		return switch (k) {
			case HOUSE, STOREHOUSE, TOWN_HALL, TAVERN, SCHOOL, LIBRARY, SHRINE, HEALER, WORKSHOP -> true;
			default -> false;
		};
	}

	/** What doing a building up to its next level costs. */
	public static double cost(Building b) {
		return COST[Math.min(MAX_LEVEL, b.level + 1)];
	}

	/**
	 * The building to do up next, if the village can afford it: the least done-up, the village's
	 * own halls before homes. Null if none, or if the village can't spare the money or the food.
	 */
	@Nullable
	public static Building next(List<Building> buildings, double treasury, double foodDays) {
		if (foodDays < FOOD_DAYS) {
			return null;
		}
		Building best = null;
		for (Building b : buildings) {
			if (!upgradable(b.kind) || b.level >= MAX_LEVEL) {
				continue;
			}
			if (best == null || b.level < best.level || (b.level == best.level && b.kind != BuildingKind.HOUSE && best.kind == BuildingKind.HOUSE)) {
				best = b;
			}
		}
		return best != null && treasury >= cost(best) + RESERVE ? best : null;
	}

	/** What the chronicle says of it. */
	public static String done(Building b) {
		String what = b.name != null ? b.name : "a " + b.kind.displayName().toLowerCase();
		return b.level >= 2 ? "The villagers put a canopy over the door of " + what + ", and more flowers round it."
				: "The villagers did up " + what + ", with flowers in pots along the front.";
	}
}
