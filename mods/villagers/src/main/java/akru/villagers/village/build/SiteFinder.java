package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

/**
 * Finds free, fairly flat land near a village centre for a building. Pure: the world is read through
 * {@link Ground}. A site needs every column of the footprint plus a one-block margin to be clear
 * (natural ground with nothing built or growing tall on it) and the ground to vary by at most
 * {@link #MAX_STEP} blocks.
 */
public final class SiteFinder {
	public static final int MAX_STEP = 2;
	public static final int MIN_DISTANCE = 8;
	public static final int MAX_DISTANCE = 40;

	public interface Ground {
		/** Height of the ground (first free block above it). */
		int height(int x, int z);

		/** True if this column is natural ground with nothing built or standing on it. */
		boolean clear(int x, int z);

		/** True if this column is open water with nothing on it; its {@link #height} is then just above the surface. */
		default boolean water(int x, int z) {
			return false;
		}

		/** True if trees or bushes stand on the column; it's still {@link #clear}, but they'd have to be felled. */
		default boolean wild(int x, int z) {
			return false;
		}

		/** True if the column is already a road or paving: a path, a street, a square. */
		default boolean road(int x, int z) {
			return false;
		}
	}

	/** How far out a dock may be from the centre: the coast is often further than the building land. */
	public static final int MAX_SHORE_DISTANCE = 64;
	/** How far above the water a dock's deck may stand. */
	public static final int MAX_DECK_HEIGHT = 2;

	/** @param facing which way the front faces ("north", "south", "east", "west") */
	public record Site(int x, int z, int y, String facing, int width, int depth) {
	}

	private SiteFinder() {
	}

	/** Searches outwards from the centre in rings; the front faces back towards the centre. */
	@Nullable
	public static Site find(Ground g, int cx, int cz, BuildingKind kind) {
		return find(g, cx, cz, kind, MIN_DISTANCE, MAX_DISTANCE);
	}

	@Nullable
	public static Site find(Ground g, int cx, int cz, BuildingKind kind, int minDistance, int maxDistance) {
		for (int r = minDistance; r <= maxDistance; r += 2) {
			for (int i = -r; i <= r; i += Math.max(1, Math.min(2, r))) {
				int[][] candidates = {{cx + i, cz - r}, {cx + i, cz + r}, {cx - r, cz + i}, {cx + r, cz + i}};
				for (int[] c : candidates) {
					String facing = facing(c[0], c[1], cx, cz);
					boolean turned = facing.equals("east") || facing.equals("west");
					int w = turned ? kind.depth() : kind.width();
					int d = turned ? kind.width() : kind.depth();
					int x0 = c[0] - w / 2;
					int z0 = c[1] - d / 2;
					Integer y = fits(g, x0, z0, w, d);
					if (y != null) {
						return new Site(x0, z0, y, facing, w, d);
					}
				}
			}
		}
		return null;
	}

	/**
	 * Finds a stretch of shore for a dock: its landward rows (nearest the centre) on clear ground,
	 * with the ground just behind them clear too, and the rest of it over open water not far below.
	 */
	@Nullable
	public static Site findShore(Ground g, int cx, int cz, BuildingKind kind) {
		return findShore(g, cx, cz, kind, MIN_DISTANCE, MAX_SHORE_DISTANCE);
	}

	@Nullable
	public static Site findShore(Ground g, int cx, int cz, BuildingKind kind, int minDistance, int maxDistance) {
		// every ring, not every other one: the shore line has to fall exactly between the deck's land and water rows
		for (int r = minDistance; r <= maxDistance; r++) {
			for (int i = -r; i <= r; i += 2) {
				int[][] candidates = {{cx + i, cz - r}, {cx + i, cz + r}, {cx - r, cz + i}, {cx + r, cz + i}};
				for (int[] c : candidates) {
					String facing = facing(c[0], c[1], cx, cz);
					boolean turned = facing.equals("east") || facing.equals("west");
					int w = turned ? kind.depth() : kind.width();
					int d = turned ? kind.width() : kind.depth();
					int x0 = c[0] - w / 2;
					int z0 = c[1] - d / 2;
					Integer y = kind == BuildingKind.PORT ? port(g, x0, z0, facing, kind.width(), kind.depth())
							: shore(g, x0, z0, facing, kind.width(), kind.depth());
					if (y != null) {
						return new Site(x0, z0, y, facing, w, d);
					}
				}
			}
		}
		return null;
	}

	/** @return the deck height if a dock fits here, else null */
	@Nullable
	static Integer shore(Ground g, int x0, int z0, String facing, int planW, int planD) {
		int landFrom = planD - BuildingKind.DOCK_LAND_ROWS;
		int min = Integer.MAX_VALUE;
		int max = Integer.MIN_VALUE;
		// the land end, and one row behind it so it can be walked onto
		for (int pz = landFrom; pz <= planD; pz++) {
			for (int px = 0; px < planW; px++) {
				int[] rc = rotate(px, pz, facing, planW, planD);
				int x = x0 + rc[0];
				int z = z0 + rc[1];
				if (g.water(x, z) || !g.clear(x, z)) {
					return null;
				}
				int h = g.height(x, z);
				min = Math.min(min, h);
				max = Math.max(max, h);
				if (max - min > MAX_STEP) {
					return null;
				}
			}
		}
		for (int pz = 0; pz < landFrom; pz++) {
			for (int px = 0; px < planW; px++) {
				int[] rc = rotate(px, pz, facing, planW, planD);
				int x = x0 + rc[0];
				int z = z0 + rc[1];
				if (!g.water(x, z)) {
					return null;
				}
				int above = max - g.height(x, z);
				if (above < 0 || above > MAX_DECK_HEIGHT) {
					return null;
				}
			}
		}
		return max;
	}

	/** Rows of a port between its land end and open water that may be either: the wharf is built out over both. */
	public static final int WHARF_ROWS = 4;

	/**
	 * Like {@link #shore} for the much wider port, which can't hope for a dead straight shore: the
	 * land end may dip into the water at its sides (only its middle, where the way in is, must be
	 * dry), and the wharf rows may be land or water as the shore wiggles. Past the wharf it must all
	 * be open water for the pier and the ship.
	 *
	 * @return the deck height if a port fits here, else null
	 */
	@Nullable
	static Integer port(Ground g, int x0, int z0, String facing, int planW, int planD) {
		int landFrom = planD - BuildingKind.DOCK_LAND_ROWS;
		int wharfFrom = landFrom - WHARF_ROWS;
		int min = Integer.MAX_VALUE;
		int max = Integer.MIN_VALUE;
		int dry = 0;
		for (int pz = landFrom; pz <= planD; pz++) {
			for (int px = 0; px < planW; px++) {
				int[] rc = rotate(px, pz, facing, planW, planD);
				int x = x0 + rc[0];
				int z = z0 + rc[1];
				boolean middle = Math.abs(px - planW / 2) <= 1;
				if (g.water(x, z)) {
					if (middle) {
						return null;
					}
					continue;
				}
				if (!g.clear(x, z)) {
					return null;
				}
				dry++;
				int h = g.height(x, z);
				min = Math.min(min, h);
				max = Math.max(max, h);
				if (max - min > MAX_STEP) {
					return null;
				}
			}
		}
		if (dry < (planD + 1 - landFrom) * planW / 2) {
			return null; // mostly water: not a shore
		}
		for (int pz = 0; pz < landFrom; pz++) {
			for (int px = 0; px < planW; px++) {
				int[] rc = rotate(px, pz, facing, planW, planD);
				int x = x0 + rc[0];
				int z = z0 + rc[1];
				int above = max - g.height(x, z);
				if (g.water(x, z)) {
					if (above < 0 || above > MAX_DECK_HEIGHT) {
						return null;
					}
				} else if (pz < wharfFrom || !g.clear(x, z) || above < 0 || above > MAX_STEP + 1) {
					return null; // land out where the ship goes, or a bank the wharf can't be laid over
				}
			}
		}
		return max;
	}

	/** @return the floor height if the area fits, else null */
	@Nullable
	static Integer fits(Ground g, int x0, int z0, int w, int d) {
		int min = Integer.MAX_VALUE;
		int max = Integer.MIN_VALUE;
		for (int x = x0 - 1; x <= x0 + w; x++) {
			for (int z = z0 - 1; z <= z0 + d; z++) {
				if (!g.clear(x, z)) {
					return null;
				}
				int h = g.height(x, z);
				min = Math.min(min, h);
				max = Math.max(max, h);
				if (max - min > MAX_STEP) {
					return null;
				}
			}
		}
		return max;
	}

	/** The way a building at (x, z) should face to look towards (cx, cz). */
	static String facing(int x, int z, int cx, int cz) {
		int dx = cx - x;
		int dz = cz - z;
		if (Math.abs(dx) > Math.abs(dz)) {
			return dx > 0 ? "east" : "west";
		}
		return dz > 0 ? "south" : "north";
	}

	/**
	 * Where a blueprint block ends up for a building facing {@code facing}: the plan faces south, so
	 * it's turned about its footprint. Returns {x, z} offsets from the site's north-west corner.
	 */
	public static int[] rotate(int x, int z, String facing, int planW, int planD) {
		return switch (facing) {
			case "north" -> new int[]{planW - 1 - x, planD - 1 - z};
			case "west" -> new int[]{planD - 1 - z, x};
			case "east" -> new int[]{z, planW - 1 - x};
			default -> new int[]{x, z};
		};
	}

	/** A plan direction turned the same way as the building. */
	public static String turn(String dir, String facing) {
		if (dir.isEmpty()) {
			return dir;
		}
		String[] order = {"south", "west", "north", "east"};
		int steps = switch (facing) {
			case "west" -> 1;
			case "north" -> 2;
			case "east" -> 3;
			default -> 0;
		};
		for (int i = 0; i < 4; i++) {
			if (order[i].equals(dir)) {
				return order[(i + steps) % 4];
			}
		}
		return dir;
	}
}
