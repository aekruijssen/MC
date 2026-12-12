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
	/** What a crop farm grows (see {@link Farms#CROPS}), else null. */
	@org.jetbrains.annotations.Nullable
	public String crop;

	private Blueprint(BuildingKind kind) {
		this.kind = kind;
	}

	enum Furnish { STORE, HALL, HOME, TAVERN, SCHOOL, LIBRARY, SHRINE, HEALER, WORKSHOP }

	/** How many looks a square can have. */
	public static final int PLAZA_VARIANTS = 3;

	public static Blueprint of(BuildingKind kind) {
		return of(kind, 0);
	}

	/** @param variant which of the kind's looks (squares have a fountain, a tree or flower beds) */
	public static Blueprint of(BuildingKind kind, int variant) {
		return of(kind, variant, 0);
	}

	/** Houses that come in two plans: the cottage, and the taller house with a sleeping loft. */
	public static final int HOUSE_VARIANTS = 2;

	/** A building of the kind, built to one of its plans and done up to {@code level} (see {@link Upgrades}). */
	public static Blueprint of(BuildingKind kind, int variant, int level) {
		Blueprint b = new Blueprint(kind);
		switch (kind) {
			case NOTICE_BOARD -> b.noticeBoard();
			case STOREHOUSE -> b.house(5, 5, 3, Furnish.STORE);
			case TOWN_HALL -> b.house(7, 9, 4, Furnish.HALL);
			case HOUSE -> {
				if (Math.floorMod(variant, HOUSE_VARIANTS) == 1) {
					b.house(5, 6, 4, Furnish.HOME);
					b.loft(5);
				} else {
					b.house(5, 6, 3, Furnish.HOME);
				}
			}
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
			case PLAZA -> b.plaza(Math.floorMod(variant, PLAZA_VARIANTS));
			case GARDEN -> b.garden();
			case CROP_FARM -> b.cropFarm(Farms.CROPS.get(Math.floorMod(variant, Farms.CROPS.size())));
			case ORCHARD -> b.orchard();
			case BEE_FARM -> b.apiary();
			case COW_FARM, SHEEP_FARM -> b.pen(kind.width(), kind.depth(), true);
			case POULTRY_FARM -> b.pen(kind.width(), kind.depth(), false);
			case FISH_FARM -> b.pond();
			case PORT -> b.port();
		}
		if (level > 0 && Upgrades.upgradable(kind)) {
			b.doneUp(kind.width(), kind.depth(), level);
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

	/** A sleeping loft over the back half of a house {@code w} wide, with a ladder up and a second bed. */
	private void loft(int w) {
		for (int x = 1; x < w - 1; x++) {
			for (int z = 1; z <= 2; z++) {
				put(x, 3, z, Part.FLOOR);
			}
		}
		for (int y = 1; y <= 3; y++) {
			put(1, y, 3, Part.LADDER, "east");
		}
		put(2, 4, 1, Part.BED_HEAD, "north");
		put(2, 4, 2, Part.BED_FOOT, "north");
	}

	/**
	 * A building done up: flowers in pots along the front (level 1), and a canopy over the door
	 * with more flowers round the back (level 2). All added outside, so the villagers can do it up
	 * a block at a time like a repair.
	 */
	private void doneUp(int w, int d, int level) {
		int door = w / 2;
		for (int x = 0; x < w; x++) {
			if (Math.abs(x - door) > 1) {
				add(x, 1, d, Part.POTTED);
			}
		}
		if (level >= 2) {
			for (int x = door - 1; x <= door + 1; x++) {
				add(x, 3, d, Part.ROOF_SLAB);
			}
			add(0, 1, -1, Part.POTTED);
			add(w - 1, 1, -1, Part.POTTED);
		}
	}

	/** Puts a block only where the plan has nothing yet. */
	private void add(int x, int y, int z, Part p) {
		if (blocks.stream().noneMatch(b -> b.x() == x && b.y() == y && b.z() == z)) {
			put(x, y, z, p);
		}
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

	/** Where on a port's plan its ship lies (x from, x to, z from, z to), and the berths for boats beside the pier. */
	public static final int[] PORT_SHIP = {0, 4, 1, 11};
	public static final int[][] PORT_BERTHS = {{9, 2}, {9, 10}};
	/** Where the traders' boats come alongside, between the moored ones. */
	public static final int[] PORT_LANDING = {9, 6};
	/** The ship's hold: its chests, on the plan. */
	public static final int[][] PORT_HOLD = {{1, 6}, {1, 7}};

	/**
	 * A port: a broad plank wharf along the shore with the harbour's chests and barrels, a long pier
	 * out from its middle, and a two-masted cargo ship moored alongside the pier, with a gap in its
	 * rail to step aboard and its cargo in chests on deck. The far side of the pier is left open for
	 * boats to tie up.
	 */
	private void port() {
		int w = BuildingKind.PORT.width();
		int d = BuildingKind.PORT.depth();
		int wharf = d - BuildingKind.DOCK_LAND_ROWS - SiteFinder.WHARF_ROWS;
		// the wharf
		for (int z = wharf; z < d; z++) {
			for (int x = 0; x < w; x++) {
				put(x, 0, z, Part.FLOOR);
			}
		}
		for (int x = 0; x < w; x += 3) {
			put(x, 0, wharf, Part.PILE);
			put(x, 0, wharf + 2, Part.PILE);
		}
		for (int x = 0; x < w; x++) {
			if (x < 5 || x > 7) {
				put(x, 1, wharf, Part.FENCE);
			}
		}
		put(0, 2, wharf, Part.LIGHT);
		put(w - 1, 2, wharf, Part.LIGHT);
		put(0, 1, d - 2, Part.CHEST, "east");
		put(w - 1, 1, d - 2, Part.CHEST, "west");
		put(0, 1, d - 1, Part.BARREL, "north");
		put(1, 1, d - 1, Part.BARREL, "north");
		put(w - 1, 1, d - 1, Part.BARREL, "north");
		put(w - 2, 1, d - 1, Part.HAY);
		// the pier
		for (int z = 0; z < wharf; z++) {
			for (int x = 5; x <= 7; x++) {
				put(x, 0, z, Part.FLOOR);
			}
			if (z % 3 == 0 || z == wharf - 1) {
				put(5, 0, z, Part.PILE);
				put(7, 0, z, Part.PILE);
			}
			boolean berth = Math.abs(z - PORT_LANDING[1]) <= 1;
			for (int[] b : PORT_BERTHS) {
				berth |= Math.abs(z - b[1]) <= 1;
			}
			if (!berth) {
				put(7, 1, z, Part.FENCE);
			}
		}
		put(5, 1, 0, Part.FENCE);
		put(5, 2, 0, Part.LIGHT);
		put(7, 2, 0, Part.LIGHT);
		// the ship, moored along the pier
		int[] s = PORT_SHIP;
		for (int z = s[2] + 1; z < s[3]; z++) {
			for (int x = s[0]; x <= s[1]; x++) {
				boolean side = x == s[0] || x == s[1];
				put(x, -3, z, Part.HULL);
				for (int y = -2; y <= 1; y++) {
					if (side) {
						if (!(y == 1 && x == s[1] && z == PORT_HOLD[0][1])) {
							put(x, y, z, Part.HULL); // (a gap in the rail on the pier side, to step aboard)
						}
					} else if (y < 0) {
						put(x, y, z, Part.HULL);
					} else if (y == 0) {
						put(x, y, z, Part.FLOOR);
					}
				}
			}
		}
		for (int x = s[0] + 1; x < s[1]; x++) {
			for (int y = -2; y <= 1; y++) {
				put(x, y, s[2], Part.HULL); // the bow
			}
		}
		for (int x = s[0]; x <= s[1]; x++) {
			for (int y = -2; y <= 2; y++) {
				put(x, y, s[3], Part.HULL); // the stern, standing higher
			}
		}
		put(2, 1, 0, Part.FENCE); // the bowsprit
		put(2, 3, s[3], Part.LIGHT);
		int[][] masts = {{4, 9}, {8, 8}};
		for (int[] m : masts) {
			for (int y = 1; y <= m[1]; y++) {
				put(2, y, m[0], Part.MAST);
			}
			for (int x = s[0]; x <= s[1]; x++) {
				for (int y = 4; y < m[1] - 1; y++) {
					put(x, y, m[0] + 1, Part.SAIL);
				}
			}
		}
		for (int[] h : PORT_HOLD) {
			put(h[0], 1, h[1], Part.CHEST, "east");
		}
		put(3, 1, 3, Part.BARREL, "north");
		put(3, 1, s[3] - 1, Part.BARREL, "north");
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
						// a stone plinth, timber posts halfway along long walls, windows, and a beam along the top
						boolean post = (edgeX && d >= 7 && z == d / 2) || (edgeZ && w >= 9 && (x == 2 || x == w - 3));
						boolean window = y == 2 && !post && ((edgeX && z % 2 == 0) || (edgeZ && Math.abs(x - w / 2) > 1));
						put(x, y, z, y == 1 && !post ? Part.STONE : post ? Part.CORNER : window ? Part.WINDOW : y == wallH ? Part.BEAM : Part.WALL);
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
		// gable roof along z: eaves hanging out past the walls, stairs climbing in from east and west, a ridge on top
		int half = w / 2;
		for (int z = -1; z <= d; z++) {
			put(-1, wallH, z, Part.ROOF_STAIRS, "east");
			put(w, wallH, z, Part.ROOF_STAIRS, "west");
		}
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
		// a window high in each gable, and lanterns on posts either side of the door
		if (half >= 2) {
			put(half, wallH + 1, 0, Part.WINDOW);
			put(half, wallH + 1, d - 1, Part.WINDOW);
		}
		put(door - 1, 1, d, Part.FENCE);
		put(door - 1, 2, d, Part.LIGHT);
		put(door + 1, 1, d, Part.FENCE);
		put(door + 1, 2, d, Part.LIGHT);
		// a chimney up the back wall where there's a hearth or a forge, smoking
		if (furnish == Furnish.HOME || furnish == Furnish.TAVERN || furnish == Furnish.WORKSHOP || furnish == Furnish.HEALER) {
			int top = wallH + half + 1;
			for (int y = 0; y <= top; y++) {
				put(w - 3, y, -1, Part.STONE);
			}
			put(w - 3, top + 1, -1, Part.CHIMNEY_TOP);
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

	/**
	 * The village square: paving in the village's two stones inside an edging, laid over the ground
	 * as it lies, round a fountain (0), a tree in a raised bed (1) or flower beds about a lamp (2), with
	 * benches facing in on each side and lamps at the corners. Each side keeps its middle open.
	 */
	private void plaza(int variant) {
		int n = BuildingKind.PLAZA.width();
		int c = n / 2;
		for (int x = 0; x < n; x++) {
			for (int z = 0; z < n; z++) {
				int ring = Math.max(Math.abs(x - c), Math.abs(z - c));
				Part pave;
				if (ring == c) {
					pave = Part.PAVE_EDGE;
				} else {
					pave = switch (variant) {
						case 0 -> ring % 2 == 0 ? Part.PAVE_A : Part.PAVE_B; // rings round the fountain
						case 1 -> (x + z) % 2 == 0 ? Part.PAVE_A : Part.PAVE_B; // a chequer
						default -> x == c || z == c || Math.abs(x - c) == Math.abs(z - c) ? Part.PAVE_B : Part.PAVE_A; // a star
					};
				}
				put(x, 0, z, pave);
			}
		}
		switch (variant) {
			case 0 -> {
				// a basin with a rim, and a column the water spills from
				for (int x = c - 2; x <= c + 2; x++) {
					for (int z = c - 2; z <= c + 2; z++) {
						int ring = Math.max(Math.abs(x - c), Math.abs(z - c));
						put(x, 1, z, ring == 2 ? Part.STONE : Part.WATER);
					}
				}
				put(c, 1, c, Part.STONE);
				put(c, 2, c, Part.STONE);
				put(c, 3, c, Part.WATER);
			}
			case 1 -> {
				// a tree in a raised bed ringed with flowers
				for (int x = c - 2; x <= c + 2; x++) {
					for (int z = c - 2; z <= c + 2; z++) {
						int ring = Math.max(Math.abs(x - c), Math.abs(z - c));
						if (ring == 2) {
							put(x, 1, z, Part.STONE);
						} else {
							put(x, 1, z, Part.SOIL);
							if (ring == 1) {
								put(x, 2, z, Part.FLOWER);
							}
						}
					}
				}
				for (int y = 2; y <= 6; y++) {
					put(c, y, c, Part.TRUNK);
				}
				for (int y = 5; y <= 8; y++) {
					int r = y <= 6 ? 2 : y == 7 ? 1 : 0;
					for (int x = c - r; x <= c + r; x++) {
						for (int z = c - r; z <= c + r; z++) {
							boolean corner = r == 2 && Math.abs(x - c) == 2 && Math.abs(z - c) == 2;
							if (!corner && !(x == c && z == c && y <= 6)) {
								put(x, y, z, Part.LEAVES);
							}
						}
					}
				}
			}
			default -> {
				// a lamp on a stone column, with four flower beds round it
				put(c, 1, c, Part.STONE);
				put(c, 2, c, Part.FENCE);
				put(c, 3, c, Part.LIGHT);
				for (int[] q : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
					for (int i = 1; i <= 2; i++) {
						for (int j = 1; j <= 2; j++) {
							int x = c + q[0] * (i + 1);
							int z = c + q[1] * (j + 1);
							put(x, 0, z, Part.SOIL);
							put(x, 1, z, Part.FLOWER);
						}
					}
				}
			}
		}
		// benches facing in, two seats each side of each middle
		for (int i : new int[]{c - 3, c - 2, c + 2, c + 3}) {
			put(i, 1, 1, Part.SEAT, "north");
			put(i, 1, n - 2, Part.SEAT, "south");
			put(1, 1, i, Part.SEAT, "west");
			put(n - 2, 1, i, Part.SEAT, "east");
		}
		for (int[] k : new int[][]{{1, 1}, {n - 2, 1}, {1, n - 2}, {n - 2, n - 2}}) {
			put(k[0], 1, k[1], Part.FENCE);
			put(k[0], 2, k[1], Part.FENCE);
			put(k[0], 3, k[1], Part.LIGHT);
		}
	}

	/** A hedged flower garden with a gap at the front and a lamp in the middle. */
	private void garden() {
		int n = BuildingKind.GARDEN.width();
		int c = n / 2;
		for (int x = 0; x < n; x++) {
			for (int z = 0; z < n; z++) {
				boolean edge = x == 0 || z == 0 || x == n - 1 || z == n - 1;
				if (edge) {
					put(x, 0, z, Part.PAVE_EDGE);
					if (!(z == n - 1 && x == c)) {
						put(x, 1, z, Part.LEAVES);
					}
				} else if (x == c && z == c) {
					put(x, 0, z, Part.PAVE_A);
					put(x, 1, z, Part.FENCE);
					put(x, 2, z, Part.LIGHT);
				} else if (x == c && z > c) {
					put(x, 0, z, Part.PAVE_A); // the way in
				} else {
					put(x, 0, z, Part.SOIL);
					put(x, 1, z, Part.FLOWER);
				}
			}
		}
	}

	// ------------------------------------------------------------------ farms

	/** A fence round the plot at ground level, with a gate in the middle of the front and lamps on the back corners. */
	private void fence(int w, int d) {
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				if (x == 0 || z == 0 || x == w - 1 || z == d - 1) {
					if (x == w / 2 && z == d - 1) {
						put(x, 1, z, Part.GATE, "south");
					} else {
						put(x, 1, z, Part.FENCE);
					}
				}
			}
		}
		put(0, 2, 0, Part.LIGHT);
		put(w - 1, 2, 0, Part.LIGHT);
		put(0, 2, d - 1, Part.LIGHT);
		put(w - 1, 2, d - 1, Part.LIGHT);
	}

	/**
	 * A field: tilled soil either side of a water channel down the middle, sown with one crop, a
	 * path in from the gate and the composter in a corner; or for sugar cane, rows of cane along two
	 * channels.
	 */
	private void cropFarm(String crop) {
		this.crop = crop;
		int w = BuildingKind.CROP_FARM.width();
		int d = BuildingKind.CROP_FARM.depth();
		boolean cane = crop.equals("sugar_cane");
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1;
				if (edge) {
					put(x, 0, z, Part.SOIL);
				} else if (z == d - 2) {
					put(x, 0, z, Part.PATH); // the headland, along the front
				} else if (x == 1 && z == 1) {
					put(x, 0, z, Part.SOIL);
				} else if (cane ? x == 2 || x == 5 : x == w / 2) {
					put(x, 0, z, Part.WATER);
				} else {
					put(x, 0, z, cane ? Part.SOIL : Part.FARMLAND);
				}
			}
		}
		for (int x = 1; x < w - 1; x++) {
			for (int z = 1; z < d - 2; z++) {
				if (x == 1 && z == 1) {
					continue;
				}
				if (cane) {
					if (x != 2 && x != 5 && x != w - 2) {
						put(x, 1, z, Part.CANE);
						put(x, 2, z, Part.CANE);
					}
				} else if (x != w / 2) {
					put(x, 1, z, Part.CROP);
				}
			}
		}
		put(1, 1, 1, Part.COMPOSTER);
		fence(w, d);
	}

	/** Four fruit trees, a row of berry bushes between them, and a path up the middle. */
	private void orchard() {
		int n = BuildingKind.ORCHARD.width();
		int c = n / 2;
		for (int x = 0; x < n; x++) {
			for (int z = 0; z < n; z++) {
				put(x, 0, z, x == c && z > 0 && z < n - 1 ? Part.PATH : Part.SOIL);
			}
		}
		for (int[] t : new int[][]{{2, 2}, {n - 3, 2}, {2, n - 3}, {n - 3, n - 3}}) {
			for (int y = 1; y <= 3; y++) {
				put(t[0], y, t[1], Part.TRUNK);
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx != 0 || dz != 0) {
						put(t[0] + dx, 3, t[1] + dz, Part.LEAVES);
					}
					put(t[0] + dx, 4, t[1] + dz, Part.LEAVES);
				}
			}
			put(t[0], 5, t[1], Part.LEAVES);
		}
		for (int x = 1; x < n - 1; x++) {
			if (x != c) {
				put(x, 1, c, Part.BERRY_BUSH);
			}
		}
		fence(n, n);
	}

	/** Three hives at the back, and flowers all round them for the bees. */
	private void apiary() {
		int n = BuildingKind.BEE_FARM.width();
		int c = n / 2;
		for (int x = 0; x < n; x++) {
			for (int z = 0; z < n; z++) {
				put(x, 0, z, x == c && z > 1 && z < n - 1 ? Part.PATH : Part.SOIL);
			}
		}
		for (int x = 1; x < n - 1; x++) {
			for (int z = 1; z < n - 1; z++) {
				if (z == 1 && (x == 1 || x == c || x == n - 2)) {
					put(x, 1, z, Part.BEEHIVE, "south");
				} else if (!(x == c && z > 1)) {
					put(x, 1, z, Part.FLOWER);
				}
			}
		}
		fence(n, n);
	}

	/**
	 * A pen: grass, a roofed shelter along the back on posts with hay under it, a water trough, and a
	 * path in from the gate. Poultry get a coop instead of the trough.
	 */
	private void pen(int w, int d, boolean trough) {
		int c = w / 2;
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				put(x, 0, z, x == c && z >= d - 3 && z < d - 1 ? Part.PATH : Part.SOIL);
			}
		}
		// the shelter: posts at the ends and a slab roof over the back two rows
		for (int y = 1; y <= 2; y++) {
			put(1, y, 2, Part.FENCE);
			put(w - 2, y, 2, Part.FENCE);
		}
		for (int x = 1; x < w - 1; x++) {
			for (int z = 1; z <= 2; z++) {
				put(x, 3, z, Part.ROOF_SLAB);
			}
		}
		put(2, 1, 1, Part.HAY);
		put(3, 1, 1, Part.HAY);
		put(2, 2, 1, Part.HAY);
		if (trough) {
			put(w - 3, 1, 1, Part.CAULDRON);
			put(w - 4, 1, 1, Part.CAULDRON);
		} else {
			put(w - 3, 1, 1, Part.COMPOSTER);
			put(w - 4, 1, 1, Part.BARREL, "south"); // the feed bin
		}
		fence(w, d);
	}

	/** A pond two deep, stocked with fish, with a grass bank, a path along the front and a fence round. */
	private void pond() {
		int n = BuildingKind.FISH_FARM.width();
		for (int x = 0; x < n; x++) {
			for (int z = 0; z < n; z++) {
				boolean edge = x == 0 || z == 0 || x == n - 1 || z == n - 1;
				if (edge) {
					put(x, 0, z, Part.SOIL);
				} else if (z == n - 2) {
					put(x, 0, z, Part.PATH);
				} else {
					put(x, -1, z, Part.WATER);
					put(x, 0, z, Part.WATER);
				}
			}
		}
		fence(n, n);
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
