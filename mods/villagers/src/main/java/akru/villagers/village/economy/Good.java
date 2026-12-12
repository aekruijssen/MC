package akru.villagers.village.economy;

import org.jetbrains.annotations.Nullable;

/** The goods a village's economy counts. Abstract: many items count as one good. */
public enum Good {
	GRAIN("Grain", 0.10, true, 0.003, "minecraft:bread"),
	PRODUCE("Vegetables and fruit", 0.12, true, 0.01, "minecraft:carrot"),
	MEAT("Meat", 0.30, true, 0.03, "minecraft:cooked_beef"),
	FISH("Fish", 0.25, true, 0.04, "minecraft:cooked_cod"),
	WOOD("Wood", 0.10, false, 0, null),
	STONE("Stone", 0.08, false, 0, null),
	ORE("Ore and coal", 0.40, false, 0, null),
	TOOLS("Tools", 2.0, false, 0, null),
	ARMS("Arms and armour", 3.0, false, 0, null),
	WOOL("Wool and cloth", 0.30, false, 0, null),
	LEATHER("Leather", 0.40, false, 0, null),
	PAPER("Paper and books", 0.30, false, 0.002, null),
	HERBS("Herbs and remedies", 0.30, false, 0.01, null);

	private final String displayName;
	/** Normal price in emeralds per unit. */
	private final double basePrice;
	private final boolean food;
	/** Share lost to spoilage per day in ordinary stores. */
	private final double spoilage;
	/** An item that stands for a meal of this food (for diet variety). */
	@Nullable
	private final String mealItem;

	Good(String displayName, double basePrice, boolean food, double spoilage, @Nullable String mealItem) {
		this.displayName = displayName;
		this.basePrice = basePrice;
		this.food = food;
		this.spoilage = spoilage;
		this.mealItem = mealItem;
	}

	public String displayName() {
		return displayName;
	}

	public double basePrice() {
		return basePrice;
	}

	public boolean food() {
		return food;
	}

	public double spoilage() {
		return spoilage;
	}

	@Nullable
	public String mealItem() {
		return mealItem;
	}

	/** Which good an item counts as, from its id (works for modded items with familiar names), or null. */
	@Nullable
	public static Good ofItem(String id) {
		String p = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		if (p.equals("emerald")) {
			return null;
		}
		if (p.equals("wheat") || p.equals("bread") || p.equals("hay_block") || p.equals("wheat_seeds") || p.equals("cookie") || p.equals("cake")) {
			return GRAIN;
		}
		if (p.matches("egg|sugar|honey_bottle|milk_bucket|carrot|potato|baked_potato|beetroot|beetroot_soup|apple|melon_slice|melon|pumpkin|pumpkin_pie|sweet_berries|glow_berries|cocoa_beans|golden_carrot|mushroom_stew|suspicious_stew")) {
			return PRODUCE;
		}
		if (p.matches("(cooked_)?(beef|porkchop|chicken|mutton|rabbit)|rabbit_stew")) {
			return MEAT;
		}
		if (p.matches("(cooked_)?(cod|salmon)|tropical_fish|pufferfish|.*_bucket_of_fish|cod_bucket|salmon_bucket")) {
			return FISH;
		}
		if (p.endsWith("_log") || p.endsWith("_planks") || p.endsWith("_wood") || p.equals("stick") || p.endsWith("_stem") || p.equals("bamboo")) {
			return WOOD;
		}
		if (p.matches("stone_bricks|stone|cobblestone|clay_ball|clay|brick|bricks|.*terracotta|granite|diorite|andesite|dripstone_block|flint|gravel|sand|sandstone|quartz")) {
			return STONE;
		}
		if (p.matches("coal|charcoal|iron_ingot|raw_iron|copper_ingot|raw_copper|gold_ingot|raw_gold|.*_nugget|redstone|lapis_lazuli|diamond")) {
			return ORE;
		}
		if (p.endsWith("_pickaxe") || p.endsWith("_axe") || p.endsWith("_shovel") || p.endsWith("_hoe") || p.equals("shears") || p.equals("fishing_rod")
				|| p.equals("compass") || p.equals("clock") || p.equals("bell")) {
			return TOOLS;
		}
		if (p.endsWith("_sword") || p.endsWith("_helmet") || p.endsWith("_chestplate") || p.endsWith("_leggings") || p.endsWith("_boots")
				|| p.equals("bow") || p.equals("crossbow") || p.equals("arrow") || p.equals("tipped_arrow") || p.equals("shield") || p.equals("feather")) {
			return ARMS;
		}
		if (p.endsWith("_wool") || p.equals("string") || p.endsWith("_carpet") || p.endsWith("_bed") || p.endsWith("_dye") || p.endsWith("_banner")) {
			return WOOL;
		}
		if (p.equals("leather") || p.equals("rabbit_hide") || p.equals("saddle") || p.equals("leather_horse_armor")) {
			return LEATHER;
		}
		if (p.equals("paper") || p.equals("book") || p.equals("writable_book") || p.equals("map") || p.equals("filled_map") || p.equals("sugar_cane")
				|| p.equals("enchanted_book") || p.equals("name_tag") || p.equals("bookshelf") || p.equals("ink_sac") || p.equals("glass_pane")) {
			return PAPER;
		}
		if (p.matches("fern|large_fern|brown_mushroom|red_mushroom|rotten_flesh|nether_wart|spider_eye|.*_potion|glowstone_dust|experience_bottle|scute|rabbit_foot")) {
			return HERBS;
		}
		return null;
	}
}
