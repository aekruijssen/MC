package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Where a new building goes, so a village grows the way a real one does: the square and the town
 * hall in the middle with the notice board beside them, the market and the tavern round the square,
 * houses in clusters with the school and the library among them (and well away from the tavern),
 * the workshops and stores together further out, and the watchtower at the edge. Pure: the world is
 * read through {@link SiteFinder.Ground}.
 *
 * <p>Like the settlement generators of the GDMC competition, it looks at every free, fairly flat
 * site within reach and scores each one: how flat it is, how near its kind likes to be to the
 * centre, how well it sits with its neighbours (by district, and the village's own job sites), and
 * whether its door opens onto a street. The front faces the nearest street, or else the centre.
 */
public final class Layout {
	/** Blocks kept free between buildings, for lanes and light. */
	public static final int GAP = 2;
	/** Blocks kept free in front of a door. */
	public static final int APRON = 3;
	/** How far out neighbours count. */
	static final double NEAR = 28;
	/** How much a site's ground may vary once it's terraced: cut into the high side, built up on the low. */
	public static final int MAX_TERRACE = 5;
	/** How far out a village may grow to find room, beyond its first ring. */
	public static final int MAX_REACH = 160;
	/** How much further each widening of the search looks. */
	static final int WIDEN = 24;
	/** How far out the village's job sites count. */
	static final double ANCHOR_NEAR = 20;

	/** The parts of a village; neighbours in the same or a friendly district sit well together. */
	public enum Zone { HEART, MARKET, HOMES, LEARNING, SACRED, CRAFT, FARM, EDGE, SHORE }

	/** A job site or other sign of what goes on at a place in the village (the farmer's composter, the butcher's smoker). */
	public record Anchor(int x, int z, Zone zone) {
	}

	/** What's already there. */
	public static final class Context {
		public final int cx;
		public final int cz;
		public final List<Building> buildings;
		public final List<Anchor> anchors;
		public final long seed;
		/** Which look to build (a crop farm's crop, a square's centrepiece); -1 to choose by the seed. */
		public int variant = -1;

		public Context(int cx, int cz, List<Building> buildings, List<Anchor> anchors, long seed) {
			this.cx = cx;
			this.cz = cz;
			this.buildings = buildings;
			this.anchors = anchors;
			this.seed = seed;
		}

		/** How far out the village reaches: its furthest building, at least 16. */
		public int radius() {
			double r = 16;
			for (Building b : buildings) {
				int[] c = b.centre();
				r = Math.max(r, Math.hypot(c[0] - cx, c[2] - cz) + Math.max(b.width, b.depth) / 2.0);
			}
			return (int) Math.ceil(r);
		}
	}

	private Layout() {
	}

	public static Zone zone(BuildingKind k) {
		return switch (k) {
			case PLAZA, TOWN_HALL, NOTICE_BOARD, WELL -> Zone.HEART;
			case MARKET_STALL, TAVERN -> Zone.MARKET;
			case HOUSE, GARDEN -> Zone.HOMES;
			case SCHOOL, LIBRARY -> Zone.LEARNING;
			case SHRINE, HEALER -> Zone.SACRED;
			case WORKSHOP -> Zone.CRAFT;
			case STOREHOUSE -> Zone.FARM;
			case WATCHTOWER -> Zone.EDGE;
			case DOCK, PORT -> Zone.SHORE;
			case CROP_FARM, ORCHARD, BEE_FARM, COW_FARM, SHEEP_FARM, POULTRY_FARM, FISH_FARM -> Zone.FARM;
		};
	}

	/** How well two districts sit side by side: 2 good neighbours, 0 indifferent, -2 kept apart. */
	public static int fit(Zone a, Zone b) {
		if (a.ordinal() > b.ordinal()) {
			Zone t = a;
			a = b;
			b = t;
		}
		return switch (a) {
			case HEART -> switch (b) {
				case HEART, MARKET -> 2;
				case SACRED, LEARNING -> 1;
				case CRAFT, FARM -> -1;
				case EDGE -> -2;
				default -> 0;
			};
			case MARKET -> switch (b) {
				case MARKET -> 2;
				case CRAFT, FARM, SHORE -> 1;
				case LEARNING -> -2;
				case SACRED -> -1;
				default -> 0;
			};
			case HOMES -> switch (b) {
				case HOMES -> 2;
				case LEARNING, SACRED -> 1;
				case CRAFT -> -1;
				default -> 0;
			};
			case LEARNING -> switch (b) {
				case LEARNING -> 2;
				case SACRED -> 1;
				case CRAFT -> -2;
				default -> 0;
			};
			case SACRED -> switch (b) {
				case SACRED -> 1;
				case CRAFT -> -1;
				default -> 0;
			};
			case CRAFT -> switch (b) {
				case CRAFT -> 2;
				case FARM, SHORE -> 1;
				default -> 0;
			};
			case FARM -> b == Zone.FARM ? 2 : 0;
			default -> 0;
		};
	}

	/** How well two kinds of building sit side by side: their districts, and a few pairs that matter more. */
	public static int fit(BuildingKind a, BuildingKind b) {
		int f = fit(zone(a), zone(b));
		if (pair(a, b, BuildingKind.TOWN_HALL, BuildingKind.NOTICE_BOARD) || pair(a, b, BuildingKind.TOWN_HALL, BuildingKind.PLAZA)) {
			f += 3;
		}
		if (pair(a, b, BuildingKind.NOTICE_BOARD, BuildingKind.PLAZA) || pair(a, b, BuildingKind.SCHOOL, BuildingKind.LIBRARY)
				|| pair(a, b, BuildingKind.MARKET_STALL, BuildingKind.PLAZA) || pair(a, b, BuildingKind.SHRINE, BuildingKind.HEALER)) {
			f += 2;
		}
		if (pair(a, b, BuildingKind.SCHOOL, BuildingKind.TAVERN) || pair(a, b, BuildingKind.SHRINE, BuildingKind.TAVERN)) {
			f -= 3;
		}
		if (pair(a, b, BuildingKind.WATCHTOWER, BuildingKind.WATCHTOWER)) {
			f -= 3; // towers spread round the edge
		}
		return f;
	}

	private static boolean pair(BuildingKind a, BuildingKind b, BuildingKind x, BuildingKind y) {
		return (a == x && b == y) || (a == y && b == x);
	}

	/** How far from the centre a kind likes to stand, in a village reaching {@code radius} blocks. */
	public static int ideal(BuildingKind k, int radius) {
		return switch (k) {
			case PLAZA -> 0;
			case NOTICE_BOARD -> 7;
			case TOWN_HALL, WELL -> 10;
			case MARKET_STALL -> 11;
			case TAVERN -> 15;
			case SHRINE, LIBRARY -> 17;
			case SCHOOL, HEALER, GARDEN -> 19;
			case HOUSE -> Math.max(18, radius - 4);
			case WORKSHOP, STOREHOUSE -> Math.max(24, radius - 2);
			case WATCHTOWER -> Math.max(26, radius + 4);
			case DOCK, PORT -> 32;
			case BEE_FARM, ORCHARD -> Math.max(24, radius);
			case CROP_FARM, COW_FARM, SHEEP_FARM, POULTRY_FARM, FISH_FARM -> Math.max(28, radius + 4);
		};
	}

	/**
	 * The best site for a building, widening the search ring by ring until one is found, so a village
	 * never gets stuck: when the land near the middle is full, the village grows outward and a new
	 * quarter begins. (A search asked to stay nearer than {@link SiteFinder#MAX_DISTANCE} isn't
	 * widened.) Null only if nothing free is left out to {@link #MAX_REACH} (or the land there
	 * isn't loaded).
	 */
	@Nullable
	public static SiteFinder.Site grow(SiteFinder.Ground g, Context c, BuildingKind kind, int minDistance, int maxDistance) {
		SiteFinder.Site s = find(g, c, kind, minDistance, maxDistance);
		if (maxDistance < SiteFinder.MAX_DISTANCE) {
			return s; // a search kept close on purpose stays close
		}
		int reach = Math.max(maxDistance, MAX_REACH);
		for (int hi = maxDistance + WIDEN; s == null && hi - WIDEN < reach; hi += WIDEN) {
			s = find(g, c, kind, Math.max(minDistance, hi - WIDEN - 4), Math.min(hi, reach));
		}
		return s;
	}

	/**
	 * The best site for a building between these distances from the centre, or null if there's no
	 * free land. Searches every other column, in each of the four facings.
	 */
	@Nullable
	public static SiteFinder.Site find(SiteFinder.Ground g, Context c, BuildingKind kind, int minDistance, int maxDistance) {
		int ideal = ideal(kind, c.radius());
		SiteFinder.Site best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		String[] facings = {"south", "north", "east", "west"};
		int from = -(maxDistance / 2) * 2; // every other column, through the centre
		for (int dx = from; dx <= maxDistance; dx += 2) {
			for (int dz = from; dz <= maxDistance; dz += 2) {
				double dist = Math.hypot(dx, dz);
				if (dist < minDistance || Math.max(Math.abs(dx), Math.abs(dz)) > maxDistance) {
					continue;
				}
				int px = c.cx + dx;
				int pz = c.cz + dz;
				if (!g.clear(px, pz)) {
					continue;
				}
				for (String facing : facings) {
					boolean turned = facing.equals("east") || facing.equals("west");
					int w = turned ? kind.depth() : kind.width();
					int d = turned ? kind.width() : kind.depth();
					int x0 = px - w / 2;
					int z0 = pz - d / 2;
					if (crowds(c, x0, z0, w, d, facing)) {
						continue;
					}
					int[] spread = flat(g, x0, z0, w, d);
					if (spread == null) {
						continue;
					}
					double score = score(g, c, kind, x0, z0, w, d, facing, spread[1], dist, ideal) - 0.15 * spread[2];
					if (score > bestScore) {
						bestScore = score;
						best = new SiteFinder.Site(x0, z0, floor(spread), facing, w, d);
					}
				}
			}
		}
		return best;
	}

	/** How good a site is; higher is better. */
	static double score(SiteFinder.Ground g, Context c, BuildingKind kind, int x0, int z0, int w, int d, String facing, int spread, double dist,
			int ideal) {
		double s = -2.0 * spread - 3.0 * Math.max(0, spread - SiteFinder.MAX_STEP); // terracing is work
		s -= 0.35 * Math.abs(dist - ideal);
		double mx = x0 + w / 2.0;
		double mz = z0 + d / 2.0;
		int neighbours = 0;
		for (Building b : c.buildings) {
			int[] bc = b.centre();
			double e = Math.hypot(bc[0] - mx, bc[2] - mz);
			if (e < NEAR) {
				s += fit(kind, b.kind) * 2.5 * (1 - e / NEAR);
				if (e < 14) {
					neighbours++;
				}
			}
		}
		double fromAnchors = 0;
		for (Anchor a : c.anchors) {
			double e = Math.hypot(a.x() - mx, a.z() - mz);
			if (e < ANCHOR_NEAR) {
				fromAnchors += fit(zone(kind), a.zone()) * (1 - e / ANCHOR_NEAR);
			}
		}
		s += Math.max(-6, Math.min(6, fromAnchors));
		if (zone(kind) != Zone.EDGE) {
			s += Math.min(3, neighbours); // a village, not a scatter
		}
		int[] door = door(x0, z0, w, d, facing);
		int street = nearestRoad(g, door[0], door[1], 4);
		if (street >= 0) {
			s += 5 - street; // opens onto a street
		}
		if (facing.equals(SiteFinder.facing(door[0], door[1], c.cx, c.cz))) {
			s += 1.5;
		}
		s += 1.5 * noise(c.seed, x0, z0, facing.hashCode());
		return s;
	}

	/** The block just outside the door of a site. */
	public static int[] door(int x0, int z0, int w, int d, String facing) {
		return switch (facing) {
			case "north" -> new int[]{x0 + w / 2, z0 - 1};
			case "east" -> new int[]{x0 + w, z0 + d / 2};
			case "west" -> new int[]{x0 - 1, z0 + d / 2};
			default -> new int[]{x0 + w / 2, z0 + d};
		};
	}

	/** Steps to the nearest road within {@code reach} (chessboard distance), or -1. */
	static int nearestRoad(SiteFinder.Ground g, int x, int z, int reach) {
		for (int r = 0; r <= reach; r++) {
			for (int i = -r; i <= r; i++) {
				if (g.road(x + i, z - r) || g.road(x + i, z + r) || g.road(x - r, z + i) || g.road(x + r, z + i)) {
					return r;
				}
			}
		}
		return -1;
	}

	/**
	 * True if the site comes too near another building (within {@link #GAP}), or one of the two
	 * would stand in front of the other's door.
	 */
	static boolean crowds(Context c, int x0, int z0, int w, int d, String facing) {
		int[] door = door(x0, z0, w, d, facing);
		int[] apron = apron(door[0], door[1], facing);
		for (Building b : c.buildings) {
			if (overlaps(x0 - GAP, z0 - GAP, x0 + w - 1 + GAP, z0 + d - 1 + GAP, b.x, b.z, b.x + b.width - 1, b.z + b.depth - 1)) {
				return true;
			}
			if (overlaps(apron[0], apron[1], apron[2], apron[3], b.x, b.z, b.x + b.width - 1, b.z + b.depth - 1)) {
				return true;
			}
			int[] bd = b.door();
			int[] ba = apron(bd[0], bd[2], b.facing);
			if (overlaps(ba[0], ba[1], ba[2], ba[3], x0, z0, x0 + w - 1, z0 + d - 1)) {
				return true;
			}
		}
		return false;
	}

	/** The area kept clear in front of a door: {@link #APRON} deep, three wide. */
	static int[] apron(int dx, int dz, String facing) {
		return switch (facing) {
			case "north" -> new int[]{dx - 1, dz - APRON + 1, dx + 1, dz};
			case "east" -> new int[]{dx, dz - 1, dx + APRON - 1, dz + 1};
			case "west" -> new int[]{dx - APRON + 1, dz - 1, dx, dz + 1};
			default -> new int[]{dx - 1, dz, dx + 1, dz + APRON - 1};
		};
	}

	static boolean overlaps(int ax0, int az0, int ax1, int az1, int bx0, int bz0, int bx1, int bz1) {
		return ax0 <= bx1 && bx0 <= ax1 && az0 <= bz1 && bz0 <= az1;
	}

	/**
	 * Whether the footprint and a one-block margin are clear and flat enough to terrace (the ground
	 * varying by at most {@link #MAX_TERRACE}).
	 *
	 * @return {highest ground, spread of the ground, columns with trees to fell}, or null
	 */
	@Nullable
	static int[] flat(SiteFinder.Ground g, int x0, int z0, int w, int d) {
		return flat(g, x0, z0, w, d, MAX_TERRACE);
	}

	@Nullable
	static int[] flat(SiteFinder.Ground g, int x0, int z0, int w, int d, int maxSpread) {
		int min = Integer.MAX_VALUE;
		int max = Integer.MIN_VALUE;
		int wild = 0;
		for (int x = x0 - 1; x <= x0 + w; x++) {
			for (int z = z0 - 1; z <= z0 + d; z++) {
				if (!g.clear(x, z)) {
					return null;
				}
				int h = g.height(x, z);
				min = Math.min(min, h);
				max = Math.max(max, h);
				if (max - min > maxSpread) {
					return null;
				}
				if (g.wild(x, z)) {
					wild++;
				}
			}
		}
		return new int[]{max, max - min, wild};
	}

	/**
	 * The floor of a site from {@link #flat}: on gentle ground the highest column, so the rest is
	 * built up; on a slope, halfway, so the high side is cut and the low side built up.
	 */
	static int floor(int[] flat) {
		return flat[1] <= SiteFinder.MAX_STEP ? flat[0] : flat[0] - flat[1] / 2;
	}

	/**
	 * Where the square goes: as near the centre as it can, with its middle clear and flat for the
	 * fountain or the tree, and most of the rest open ground or path to pave. The paving goes round
	 * anything already standing (the bell, a lamp), so it needn't all be clear.
	 */
	@Nullable
	public static SiteFinder.Site findPlaza(SiteFinder.Ground g, Context c, int maxDistance) {
		int n = BuildingKind.PLAZA.width();
		SiteFinder.Site best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int dx = -maxDistance; dx <= maxDistance; dx++) {
			for (int dz = -maxDistance; dz <= maxDistance; dz++) {
				double dist = Math.hypot(dx, dz);
				if (dist > maxDistance) {
					continue;
				}
				int x0 = c.cx + dx - n / 2;
				int z0 = c.cz + dz - n / 2;
				boolean taken = false;
				for (Building b : c.buildings) {
					if (overlaps(x0 - 1, z0 - 1, x0 + n, z0 + n, b.x, b.z, b.x + b.width - 1, b.z + b.depth - 1)) {
						taken = true;
						break;
					}
				}
				if (taken) {
					continue;
				}
				int[] middle = flat(g, x0 + n / 2 - 2, z0 + n / 2 - 2, 5, 5, SiteFinder.MAX_STEP);
				if (middle == null || middle[1] > 1) {
					continue;
				}
				int open = 0;
				for (int x = x0; x < x0 + n; x++) {
					for (int z = z0; z < z0 + n; z++) {
						if ((g.clear(x, z) || g.road(x, z)) && Math.abs(g.height(x, z) - middle[0]) <= 2) {
							open++;
						}
					}
				}
				double frac = open / (double) (n * n);
				if (frac < 0.6) {
					continue;
				}
				double score = 10 * frac - 0.6 * dist - 1.5 * middle[1];
				if (score > bestScore) {
					bestScore = score;
					best = new SiteFinder.Site(x0, z0, middle[0], "south", n, n);
				}
			}
		}
		return best;
	}

	/** A steady pseudo-random number in [0, 1) for a place, so the same village always grows the same way. */
	public static double noise(long seed, int x, int z, int salt) {
		long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return (h >>> 11) * 0x1.0p-53;
	}
}
