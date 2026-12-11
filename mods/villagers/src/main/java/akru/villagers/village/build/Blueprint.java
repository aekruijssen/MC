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

	enum Furnish { STORE, HALL, HOME, TAVERN, SCHOOL, LIBRARY, SHRINE, HEALER, WORKSHOP }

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
			case WELL -> b.well();
			case TAVERN -> b.house(9, 8, 4, Furnish.TAVERN);
			case SCHOOL -> b.house(7, 7, 3, Furnish.SCHOOL);
			case LIBRARY -> b.house(7, 7, 4, Furnish.LIBRARY);
			case SHRINE -> b.house(5, 6, 4, Furnish.SHRINE);
			case HEALER -> b.house(5, 6, 3, Furnish.HEALER);
			case WORKSHOP -> b.house(7, 6, 4, Furnish.WORKSHOP);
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
		put(0, 1, 3, Part.NAME_SIGN, "south");
	}

	/** A stone-rimmed well with water in the middle, posts at the corners and a little roof. */
	private void well() {
		for (int x = 0; x < 3; x++) {
			for (int z = 0; z < 3; z++) {
				boolean middle = x == 1 && z == 1;
				put(x, 0, z, middle ? Part.WATER : Part.STONE);
				put(x, 1, z, middle ? Part.AIR : Part.STONE);
				put(x, 4, z, Part.ROOF_SLAB);
			}
		}
		for (int y = 2; y < 4; y++) {
			put(0, y, 0, Part.FENCE);
			put(2, y, 0, Part.FENCE);
			put(0, y, 2, Part.FENCE);
			put(2, y, 2, Part.FENCE);
		}
		put(1, 1, 3, Part.NAME_SIGN, "south");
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
		put(1, 3, 3, Part.NAME_SIGN, "south");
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
		switch (furnish) {
			case HOME -> {
				put(1, 1, 1, Part.BED_HEAD, "north");
				put(1, 1, 2, Part.BED_FOOT, "north");
				put(w - 2, 1, 1, Part.CHEST, "south");
				put(w - 2, 1, 2, Part.TABLE);
				put(w - 2, 1, 3, Part.CRAFTING);
			}
			case STORE -> {
				for (int x = 1; x < w - 1; x++) {
					put(x, 1, 1, Part.BARREL, "south");
					put(x, 2, 1, Part.BARREL, "south");
				}
				put(1, 1, 2, Part.CHEST, "east");
				put(w - 2, 1, 2, Part.CHEST, "west");
				// the farmers' composter by the door, for what can't be kept
				put(w - 1, 1, d, Part.COMPOSTER);
			}
			case HALL -> {
				put(half, 1, 1, Part.LECTERN, "south");
				put(half, 3, 1, Part.BANNER, "south");
				for (int z = 3; z < d - 2; z += 2) {
					put(1, 1, z, Part.SEAT, "east");
					put(w - 2, 1, z, Part.SEAT, "west");
				}
				put(half - 1, 1, 2, Part.TABLE);
				put(half - 1, 2, 2, Part.TABLE_TOP);
				put(half + 1, 1, 2, Part.TABLE);
				put(half + 1, 2, 2, Part.TABLE_TOP);
				// maps of the land, and a chest for the village's papers
				put(1, 1, 1, Part.CARTOGRAPHY);
				put(w - 2, 1, 1, Part.CHEST, "south");
			}
			case TAVERN -> tavern(w, d);
			case SCHOOL -> {
				// the teacher's lectern at the front, books behind, desks in rows facing it
				put(half, 1, 1, Part.LECTERN, "south");
				for (int x = 1; x < w - 1; x++) {
					if (x != half) {
						put(x, 1, 1, Part.BOOKSHELF);
						put(x, 1, 3, Part.TABLE);
						put(x, 2, 3, Part.TABLE_TOP);
						put(x, 1, 4, Part.SEAT, "south");
					}
				}
			}
			case LIBRARY -> {
				for (int z = 1; z < d - 2; z++) {
					for (int y = 1; y <= wallH - 1; y++) {
						put(1, y, z, Part.BOOKSHELF);
						put(w - 2, y, z, Part.BOOKSHELF);
					}
				}
				put(half, 1, 1, Part.LECTERN, "south");
				put(half, 1, 3, Part.TABLE);
				put(half, 2, 3, Part.LIGHT);
				put(half - 1, 1, 3, Part.SEAT, "west");
				put(half + 1, 1, 3, Part.SEAT, "east");
			}
			case SHRINE -> {
				// an altar with candles, the keeper's brewing stand, and benches facing it
				put(half, 1, 1, Part.BEAM);
				put(half, 2, 1, Part.CANDLE);
				put(half - 1, 1, 1, Part.CANDLE);
				put(half + 1, 1, 1, Part.BREWING);
				put(half, 3, 1, Part.BANNER, "south");
				put(half - 1, 1, 3, Part.SEAT, "south");
				put(half + 1, 1, 3, Part.SEAT, "south");
			}
			case HEALER -> {
				put(1, 1, 1, Part.BED_HEAD, "north");
				put(1, 1, 2, Part.BED_FOOT, "north");
				put(w - 2, 1, 1, Part.BREWING);
				put(w - 2, 1, 2, Part.CAULDRON);
				put(half, 1, 1, Part.CHEST, "south");
			}
			case WORKSHOP -> {
				// a forge along the back wall, the anvil and a chest of tools in the middle
				put(1, 1, 1, Part.SMITHING);
				put(2, 1, 1, Part.CRAFTING);
				put(half, 1, 1, Part.GRINDSTONE, "south");
				put(w - 3, 1, 1, Part.BLAST_FURNACE, "south");
				put(w - 2, 1, 1, Part.STONECUTTER, "south");
				put(1, 1, 2, Part.ANVIL, "east");
				put(w - 2, 1, 2, Part.CHEST, "west");
			}
		}
		if (furnish != Furnish.HOME) {
			// the name above the door
			put(half, 3, d, Part.NAME_SIGN, "south");
		}
	}

	/** Barrels and the cook's smoker behind a bar, stools at it, and tables with benches. */
	private void tavern(int w, int d) {
		int half = w / 2;
		for (int x = 1; x < w - 1; x++) {
			put(x, 1, 1, x == 3 ? Part.SMOKER : Part.BARREL, "south");
		}
		put(1, 2, 1, Part.BARREL, "south");
		put(w - 2, 2, 1, Part.BARREL, "south");
		// the bar, with a way round at the east end
		for (int x = 1; x < w - 2; x++) {
			put(x, 1, 3, Part.BEAM);
		}
		put(1, 2, 3, Part.LIGHT);
		for (int x = 1; x < w - 2; x += 2) {
			put(x, 1, 4, Part.SEAT, "south");
		}
		// two tables, one with a cloth and one with a lantern
		put(2, 1, d - 3, Part.TABLE);
		put(2, 2, d - 3, Part.TABLE_TOP);
		put(1, 1, d - 3, Part.SEAT, "west");
		put(3, 1, d - 3, Part.SEAT, "east");
		put(w - 3, 1, d - 3, Part.TABLE);
		put(w - 3, 2, d - 3, Part.LIGHT);
		put(w - 4, 1, d - 3, Part.SEAT, "west");
		put(w - 2, 1, d - 3, Part.SEAT, "east");
		put(half, 3, 1, Part.BANNER, "south");
	}
}
