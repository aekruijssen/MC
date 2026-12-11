package akru.villagers.village.build;

import akru.villagers.village.economy.Good;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The village's farms: who works each, what each yields, which the village needs next, and where
 * what they make goes. Pure.
 *
 * <p>A village builds the farm it's short of: a field of wheat when bread runs low, of sugar cane
 * when the library wants paper, a cow farm for meat or for the tavern's milk, bees for its honey,
 * sheep for wool, a fish pond by the water. What the farm makes goes to the stores, except what a
 * particular place needs: honey, milk and eggs to the tavern's kitchen, sugar cane to the library.
 */
public final class Farms {
	/** What a crop farm grows, by {@link Building#crop}. */
	public static final List<String> CROPS = List.of("wheat", "carrots", "potatoes", "beetroots", "sugar_cane");

	/** A farm the village means to build, why, and (for a crop farm) what it'll grow. */
	public record Plan(BuildingKind kind, String why, @Nullable String crop) {
	}

	private Farms() {
	}

	public static boolean farm(BuildingKind k) {
		return switch (k) {
			case CROP_FARM, ORCHARD, BEE_FARM, COW_FARM, SHEEP_FARM, POULTRY_FARM, FISH_FARM -> true;
			default -> false;
		};
	}

	/** The trade that works a farm. */
	public static String worker(BuildingKind k) {
		return switch (k) {
			case SHEEP_FARM -> "shepherd";
			case COW_FARM, POULTRY_FARM -> "butcher";
			case FISH_FARM -> "fisherman";
			default -> "farmer";
		};
	}

	/** True if someone of this trade works this kind of farm. */
	public static boolean works(String profession, BuildingKind k) {
		String p = profession.contains(":") ? profession.substring(profession.indexOf(':') + 1) : profession;
		return farm(k) && worker(k).equals(p);
	}

	/** What a farm adds to the stores each day, by good. */
	public static Map<Good, Double> yield(BuildingKind k, @Nullable String crop) {
		return switch (k) {
			case CROP_FARM -> "sugar_cane".equals(crop) ? Map.of(Good.PAPER, 3.0) : "wheat".equals(crop) || crop == null
					? Map.of(Good.GRAIN, 8.0) : Map.of(Good.PRODUCE, 8.0);
			case ORCHARD -> Map.of(Good.PRODUCE, 5.0);
			case BEE_FARM -> Map.of(Good.HERBS, 1.5, Good.PRODUCE, 1.0);
			case COW_FARM -> Map.of(Good.MEAT, 3.0, Good.LEATHER, 0.5);
			case SHEEP_FARM -> Map.of(Good.WOOL, 4.0, Good.MEAT, 1.0);
			case POULTRY_FARM -> Map.of(Good.MEAT, 2.0, Good.PRODUCE, 1.0);
			case FISH_FARM -> Map.of(Good.FISH, 4.0);
			default -> Map.of();
		};
	}

	/** Where something from a farm goes: the tavern's kitchen, the library, or (null) the stores. */
	@Nullable
	public static BuildingKind destination(String item) {
		return switch (item) {
			case "minecraft:honey_bottle", "minecraft:milk_bucket", "minecraft:egg", "minecraft:sugar" -> BuildingKind.TAVERN;
			// the healer's herbs, and wax for salves
			case "minecraft:honeycomb", "minecraft:fern", "minecraft:large_fern" -> BuildingKind.HEALER;
			case "minecraft:sugar_cane", "minecraft:paper" -> BuildingKind.LIBRARY;
			default -> null;
		};
	}

	/**
	 * The farm a village needs most, or null if it has what it needs.
	 *
	 * @param people  how many live there
	 * @param have    the farms it has, by kind
	 * @param crops   what its crop farms grow
	 * @param daysOf  how many days of each good the stores hold
	 * @param tavern  it has a tavern (that wants honey and milk)
	 * @param library it has a library (that wants paper)
	 * @param shore   it's by water
	 */
	@Nullable
	public static Plan wanted(int people, Map<BuildingKind, Integer> have, List<String> crops, Map<Good, Double> daysOf, boolean tavern,
			boolean library, boolean shore) {
		int farms = have.values().stream().mapToInt(Integer::intValue).sum();
		if (people < 3 || farms >= people / 3 + 1) {
			return null;
		}
		int fields = have.getOrDefault(BuildingKind.CROP_FARM, 0);
		if (days(daysOf, Good.GRAIN) < 12 && fields < 3) {
			return new Plan(BuildingKind.CROP_FARM, "to grow wheat for bread", "wheat");
		}
		if (days(daysOf, Good.MEAT) < 10 && have.getOrDefault(BuildingKind.COW_FARM, 0) == 0) {
			return new Plan(BuildingKind.COW_FARM, "for beef and milk", null);
		}
		if (days(daysOf, Good.PRODUCE) < 10 && fields < 3) {
			String crop = crops.contains("potatoes") ? crops.contains("carrots") ? "beetroots" : "carrots" : "potatoes";
			return new Plan(BuildingKind.CROP_FARM, "to grow " + crop + " for the pot", crop);
		}
		if (library && days(daysOf, Good.PAPER) < 15 && !crops.contains("sugar_cane") && fields < 3) {
			return new Plan(BuildingKind.CROP_FARM, "to grow sugar cane for the library's paper", "sugar_cane");
		}
		if (days(daysOf, Good.WOOL) < 15 && have.getOrDefault(BuildingKind.SHEEP_FARM, 0) == 0) {
			return new Plan(BuildingKind.SHEEP_FARM, "for wool", null);
		}
		if (shore && days(daysOf, Good.FISH) < 10 && have.getOrDefault(BuildingKind.FISH_FARM, 0) == 0) {
			return new Plan(BuildingKind.FISH_FARM, "to raise fish", null);
		}
		if (tavern && have.getOrDefault(BuildingKind.BEE_FARM, 0) == 0 && people >= 6) {
			return new Plan(BuildingKind.BEE_FARM, "for honey for the tavern", null);
		}
		if (tavern && have.getOrDefault(BuildingKind.COW_FARM, 0) == 0) {
			return new Plan(BuildingKind.COW_FARM, "for milk for the tavern", null);
		}
		if (days(daysOf, Good.MEAT) < 15 && have.getOrDefault(BuildingKind.POULTRY_FARM, 0) == 0 && people >= 5) {
			return new Plan(BuildingKind.POULTRY_FARM, "for eggs and chicken", null);
		}
		if (days(daysOf, Good.PRODUCE) < 20 && have.getOrDefault(BuildingKind.ORCHARD, 0) == 0 && people >= 6) {
			return new Plan(BuildingKind.ORCHARD, "for fruit", null);
		}
		return null;
	}

	private static double days(Map<Good, Double> daysOf, Good g) {
		return daysOf.getOrDefault(g, 999.0);
	}

	/** What's growing, in words: "wheat", "sugar cane". */
	public static String cropName(@Nullable String crop) {
		return crop == null ? "wheat" : crop.equals("beetroots") ? "beetroot" : crop.replace('_', ' ');
	}

	/** How many animals a farm keeps; it's topped up to this when its herd runs low. */
	public static int herd(BuildingKind k) {
		return switch (k) {
			case COW_FARM -> 3;
			case SHEEP_FARM -> 4;
			case POULTRY_FARM -> 5;
			case FISH_FARM -> 4;
			case BEE_FARM -> 3;
			default -> 0;
		};
	}
}
