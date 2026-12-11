package akru.villagers.village.build;

import java.util.ArrayList;
import java.util.List;

/**
 * The block plan of a civic building, facing south (+z), with the origin at its north-west corner on
 * the floor level. Pure: it says which {@link Part} goes where, and the style picks the blocks.
 */
public final class Blueprint {
	/**
	 * @param facing for directional parts, which way they face in the south-facing plan: "north",
	 *               "south", "east", "west" or "" (none)
	 */
	public record Block(int x, int y, int z, Part part, String facing) {
	}

	public final BuildingKind kind;
	public final List<Block> blocks = new ArrayList<>();
	public int height;

	private Blueprint(BuildingKind kind) {
		this.kind = kind;
	}

	enum Furnish { STORE, HALL, HOME }

	public static Blueprint of(BuildingKind kind) {
		Blueprint b = new Blueprint(kind);
		switch (kind) {
			case NOTICE_BOARD -> b.noticeBoard();
			case STOREHOUSE -> b.house(5, 5, 3, Furnish.STORE);
			case TOWN_HALL -> b.house(7, 9, 4, Furnish.HALL);
			case HOUSE -> b.house(5, 6, 3, Furnish.HOME);
			case WATCHTOWER -> b.watchtower();
			case MARKET_STALL -> b.stall();
			case DOCK -> b.dock();
		}
		for (Block x : b.blocks) {
			b.height = Math.max(b.height, x.y() + 1);
		}
		return b;
	}

	private void put(int x, int y, int z, Part p) {
		put(x, y, z, p, "");
	}

	private void put(int x, int y, int z, Part p, String facing) {
		blocks.removeIf(b -> b.x() == x && b.y() == y && b.z() == z);
		blocks.add(new Block(x, y, z, p, facing));
	}

	/** Two posts holding a board with notices on its south face, under a little roof. */
	private void noticeBoard() {
		put(0, 0, 0, Part.FENCE);
		put(2, 0, 0, Part.FENCE);
		for (int x = 0; x < 3; x++) {
			put(x, 1, 0, Part.BOARD);
			put(x, 2, 0, Part.BOARD);
			put(x, 3, 0, Part.ROOF_SLAB);
			put(x, 1, 1, Part.SIGN, "south");
			put(x, 2, 1, Part.SIGN, "south");
		}
	}

	/**
	 * A plank pier: piles at the corners and every third row, rails along both sides with a gap to
	 * step into a boat, lanterns at the far end, and barrels for the catch on the shore end.
	 */
	private void dock() {
		int w = BuildingKind.DOCK.width();
		int d = BuildingKind.DOCK.depth();
		int pier = d - BuildingKind.DOCK_LAND_ROWS;
		for (int z = 0; z < d; z++) {
			for (int x = 0; x < w; x++) {
				put(x, 0, z, Part.FLOOR);
			}
		}
		for (int z = 0; z < pier; z += 3) {
			put(0, 0, z, Part.PILE);
			put(w - 1, 0, z, Part.PILE);
		}
		put(0, 0, pier - 1, Part.PILE);
		put(w - 1, 0, pier - 1, Part.PILE);
		for (int z = 0; z < pier; z++) {
			if (z != 2) {
				put(0, 1, z, Part.FENCE);
			}
			put(w - 1, 1, z, Part.FENCE);
		}
		put(1, 1, 0, Part.FENCE);
		put(0, 2, 0, Part.LIGHT);
		put(w - 1, 2, 0, Part.LIGHT);
		put(0, 1, d - 1, Part.BARREL, "north");
		put(w - 1, 1, d - 1, Part.BARREL, "north");
	}

	/** Four log posts with a ladder up the middle to a railed lookout under a little roof. */
	private void watchtower() {
		int top = 6;
		for (int y = 0; y <= top + 3; y++) {
			put(0, y, 0, Part.CORNER);
			put(2, y, 0, Part.CORNER);
			put(0, y, 2, Part.CORNER);
			put(2, y, 2, Part.CORNER);
		}
		for (int y = 0; y < top; y++) {
			put(1, y, 0, Part.WALL);
			put(1, y, 1, Part.LADDER, "south");
		}
		for (int x = 0; x < 3; x++) {
			for (int z = 0; z < 3; z++) {
				if (!(x == 1 && z == 1) && (x == 1 || z == 1)) {
					put(x, top, z, Part.FLOOR);
				}
			}
		}
		put(1, top, 1, Part.LADDER, "south");
		put(1, top + 1, 0, Part.WALL);
		put(1, top + 1, 2, Part.FENCE);
		put(0, top + 1, 1, Part.FENCE);
		put(2, top + 1, 1, Part.FENCE);
		for (int x = 0; x < 3; x++) {
			for (int z = 0; z < 3; z++) {
				put(x, top + 4, z, Part.ROOF_SLAB);
			}
		}
	}

	/** A market stall: posts, a counter with a barrel, and an awning in the village's colours. */
	private void stall() {
		for (int y = 0; y < 3; y++) {
			put(0, y, 0, Part.FENCE);
			put(2, y, 0, Part.FENCE);
			put(0, y, 2, Part.FENCE);
			put(2, y, 2, Part.FENCE);
		}
		put(1, 0, 0, Part.BARREL, "south");
		put(0, 0, 1, Part.WALL);
		put(2, 0, 1, Part.WALL);
		put(1, 0, 2, Part.BEAM);
		for (int x = 0; x < 3; x++) {
			for (int z = 0; z < 3; z++) {
				put(x, 3, z, Part.AWNING);
			}
		}
	}

	/**
	 * A rectangular house: floor, log corners, plank walls with windows, a door in the middle of the
	 * south wall, a gable roof running north-south, and its furnishings.
	 *
	 * @param furnish barrels and chests for a store, lectern, banner and benches for a hall, a bed and chest for a home
	 */
	private void house(int w, int d, int wallH, Furnish furnish) {
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				put(x, 0, z, Part.FLOOR);
				boolean edgeX = x == 0 || x == w - 1;
				boolean edgeZ = z == 0 || z == d - 1;
				for (int y = 1; y <= wallH; y++) {
					if (edgeX && edgeZ) {
						put(x, y, z, Part.CORNER);
					} else if (edgeX || edgeZ) {
						boolean window = y == 2 && ((edgeX && z % 2 == 0) || (edgeZ && x % 2 == 0 && x != w / 2));
						put(x, y, z, window ? Part.WINDOW : y == wallH ? Part.BEAM : Part.WALL);
					} else {
						put(x, y, z, Part.AIR);
					}
				}
			}
		}
		// door
		int door = w / 2;
		put(door, 1, d - 1, Part.DOOR_LOWER, "south");
		put(door, 2, d - 1, Part.DOOR_UPPER, "south");
		// gable roof along z: stairs climbing in from east and west, a ridge on top
		int half = w / 2;
		for (int i = 0; i <= half; i++) {
			int y = wallH + 1 + i;
			for (int z = -1; z <= d; z++) {
				if (i == half && w % 2 == 1) {
					put(half, y, z, Part.ROOF_SLAB);
				} else {
					put(i, y, z, Part.ROOF_STAIRS, "east");
					put(w - 1 - i, y, z, Part.ROOF_STAIRS, "west");
				}
			}
			// close the gable ends
			for (int x = i + 1; x < w - 1 - i; x++) {
				put(x, y, 0, Part.WALL);
				put(x, y, d - 1, Part.WALL);
				for (int z = 1; z < d - 1; z++) {
					put(x, y, z, Part.AIR);
				}
			}
		}
		// inside
		put(1, 1, d - 2, Part.LIGHT);
		put(w - 2, 1, d - 2, Part.LIGHT);
		if (furnish == Furnish.HOME) {
			put(1, 1, 1, Part.BED_HEAD, "north");
			put(1, 1, 2, Part.BED_FOOT, "north");
			put(w - 2, 1, 1, Part.CHEST, "south");
			put(w - 2, 1, 2, Part.TABLE);
		} else if (furnish == Furnish.STORE) {
			for (int x = 1; x < w - 1; x++) {
				put(x, 1, 1, Part.BARREL, "south");
				put(x, 2, 1, Part.BARREL, "south");
			}
			put(1, 1, 2, Part.CHEST, "east");
			put(w - 2, 1, 2, Part.CHEST, "west");
		} else {
			put(half, 1, 1, Part.LECTERN, "south");
			put(half, 3, 1, Part.BANNER, "south");
			for (int z = 3; z < d - 2; z += 2) {
				put(1, 1, z, Part.SEAT, "east");
				put(w - 2, 1, z, Part.SEAT, "west");
			}
			put(half - 1, 1, 2, Part.TABLE);
			put(half + 1, 1, 2, Part.TABLE);
		}
	}
}
