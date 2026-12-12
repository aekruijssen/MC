package akru.villagers.village.build;

/** The role a block plays in a building; each village style fills these with its own blocks. */
public enum Part {
	FLOOR, WALL, CORNER, BEAM, ROOF_STAIRS, ROOF_SLAB, ROOF_TOP, FENCE, DOOR_LOWER, DOOR_UPPER, WINDOW, LIGHT, BOARD, SIGN,
	BARREL, CHEST, LECTERN, BANNER, TABLE, SEAT, AIR, BED_HEAD, BED_FOOT, LADDER, AWNING,
	/** A post at deck level that carries on down through the water to the bed. */
	PILE,
	/** The sign by the door with the place's name on it. */
	NAME_SIGN,
	/** A cloth over a table (carpet in the village's colour). */
	TABLE_TOP,
	/** Stone of the village's foundation, for well rims and hearths. */
	STONE, WATER, CANDLE, BOOKSHELF,
	/** Paving of a square: two blocks in a pattern, and the edging round it. Laid on the ground where it lies. */
	PAVE_A, PAVE_B, PAVE_EDGE,
	/** Grass to grow flowers in, a flower (one of the village's), hedge or tree leaves, and a tree trunk. */
	SOIL, FLOWER, LEAVES, TRUNK,
	/** A smoking chimney top (a campfire). */
	CHIMNEY_TOP,
	// workstations: the vanilla job sites, so the right villagers come to work here
	CRAFTING, SMITHING, ANVIL, GRINDSTONE, BREWING, CAULDRON, COMPOSTER, CARTOGRAPHY, FLETCHING, LOOM, SMOKER, BLAST_FURNACE, STONECUTTER,
	/** Farms: tilled soil, the crop on it, sugar cane, berry bushes, hives, hay, a gate, a path. */
	FARMLAND, CROP, CANE, BERRY_BUSH, BEEHIVE, HAY, GATE, PATH,
	/** A flower in a pot, standing by the door of a house that's been done up. */
	POTTED,
	/** A ship's timbers, its masts and its sails. */
	HULL, MAST, SAIL;

	/** True for blocks that are a vanilla villager's job site. */
	public boolean jobSite() {
		return switch (this) {
			case BARREL, LECTERN, SMITHING, GRINDSTONE, BREWING, CAULDRON, COMPOSTER, CARTOGRAPHY, FLETCHING, LOOM, SMOKER, BLAST_FURNACE, STONECUTTER -> true;
			default -> false;
		};
	}
}
