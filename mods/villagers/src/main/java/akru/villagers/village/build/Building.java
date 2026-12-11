package akru.villagers.village.build;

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

	/** True if the block position is part of this building (with a one-block margin for its roof and signs). */
	public boolean contains(int bx, int by, int bz) {
		return bx >= x - 1 && bx <= x + width && bz >= z - 1 && bz <= z + depth && by >= y - 1 && by <= y + height + 1;
	}
}
