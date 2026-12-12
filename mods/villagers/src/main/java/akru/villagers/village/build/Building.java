package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

/** A building the mod placed in a village: its kind and the box it occupies. Saved with the village. */
public final class Building {
	public BuildingKind kind;
	public int x;
	public int y;
	public int z;
	/** Footprint as placed (already turned), and height. */
	public int width;
	public int depth;
	public int height;
	public String facing = "south";
	public String built = "";
	/** The name on its sign, if it has one. */
	@Nullable
	public String name;
	/** Key of the establishment it houses (the tavern, the school), if any. */
	@Nullable
	public String establishment;
	/** What a crop farm grows (see {@link Farms#CROPS}). */
	@Nullable
	public String crop;
	/** Which of its kind's plans it was built to (houses come in more than one). */
	public int variant;
	/** How far it's been done up since (see {@link Upgrades}). */
	public int level;

	/** True if the block position is part of this building (with a one-block margin for its roof and signs). */
	public boolean contains(int bx, int by, int bz) {
		return bx >= x - 1 && bx <= x + width && bz >= z - 1 && bz <= z + depth && by >= y - 1 && by <= y + height + 1;
	}

	/** The middle of the building, at floor level. */
	public int[] centre() {
		return new int[]{x + width / 2, y + 1, z + depth / 2};
	}

	/** The block just outside the door, at floor level (front is the side it faces). */
	public int[] door() {
		return switch (facing) {
			case "north" -> new int[]{x + width / 2, y + 1, z - 1};
			case "east" -> new int[]{x + width, y + 1, z + depth / 2};
			case "west" -> new int[]{x - 1, y + 1, z + depth / 2};
			default -> new int[]{x + width / 2, y + 1, z + depth};
		};
	}
}
