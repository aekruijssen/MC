package akru.villagers.village.build;

/** The role a block plays in a building; each village style fills these with its own blocks. */
public enum Part {
	FLOOR, WALL, CORNER, BEAM, ROOF_STAIRS, ROOF_SLAB, ROOF_TOP, FENCE, DOOR_LOWER, DOOR_UPPER, WINDOW, LIGHT, BOARD, SIGN,
	BARREL, CHEST, LECTERN, BANNER, TABLE, SEAT, AIR, BED_HEAD, BED_FOOT, LADDER, AWNING,
	/** A post at deck level that carries on down through the water to the bed. */
	PILE
}
