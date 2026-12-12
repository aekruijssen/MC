package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The roads a village lays, a block at a time. Inside the village its builders lay the streets: a
 * lane from each door to the nearest street, and a wider street from the square out to where each
 * trail leaves. Out in the country, road crews lay the trails to the villages it knows by land, each
 * village its own half, with a signpost where the trail leaves and lamps along the way. The ways are
 * found by {@link PathFinder}; this keeps the steps still to lay. Pure; saved with the village.
 */
public final class Roads {
	/** Plans made before roads followed the land are dropped and made again. */
	public static final int VERSION = 2;
	/** A lamp beside a trail every this many blocks. */
	public static final int LAMP_EVERY = 24;
	/** A lamp beside a main street every this many blocks. */
	public static final int STREET_LAMP_EVERY = 12;
	/** Steps the builders may have waiting at most, so a big village doesn't plan forever. */
	public static final int MAX_PENDING = 1500;
	/** Trail steps waiting at most. */
	public static final int MAX_TRAIL = 6000;
	/** Steps at the start of a lane that don't count as meeting a road (the door's own step may be path). */
	static final int OWN_STEPS = 3;

	public enum Kind { PATH, LAMP, SIGN }

	/** One thing to lay: a path block, a lamp post or a signpost, at a column. */
	public static final class Step {
		public int x;
		public int z;
		public Kind kind = Kind.PATH;
		/** Which road it's part of ("door:12,40", "to:3"). */
		public String road = "";
		/** A lane stops when it meets a road already laid. */
		public boolean joins;
		/** For a signpost: its words, and the way it points (degrees, 0 = south, clockwise as Minecraft's yaw). */
		@Nullable
		public String text;
		public float yaw;

		public static Step of(int x, int z, Kind kind, String road, boolean joins) {
			Step s = new Step();
			s.x = x;
			s.z = z;
			s.kind = kind;
			s.road = road;
			s.joins = joins;
			return s;
		}
	}

	/** Old saves have none. */
	public int version;
	/** Steps in the village, for its builders. */
	public List<Step> todo = new ArrayList<>();
	/** Steps out in the country, for the road crews. */
	public List<Step> trail = new ArrayList<>();
	public Set<String> planned = new LinkedHashSet<>();
	/** Blocks laid so far. */
	public int laid;

	/** Drops plans from before roads followed the land. True if it did. */
	public boolean upgrade() {
		if (version >= VERSION) {
			return false;
		}
		todo = new ArrayList<>();
		trail = new ArrayList<>();
		planned = new LinkedHashSet<>();
		version = VERSION;
		return true;
	}

	public boolean busy() {
		return !todo.isEmpty();
	}

	@Nullable
	public Step next() {
		return todo.isEmpty() ? null : todo.get(0);
	}

	/** The step's done (or can't be done); returns it. */
	public Step done(boolean counted) {
		Step s = todo.remove(0);
		if (counted) {
			laid++;
		}
		return s;
	}

	/** It met a road already there: the rest of this lane needn't be laid. */
	public void joined(String road) {
		todo.removeIf(s -> s.road.equals(road));
	}

	/**
	 * Plans a street or lane for the builders along these columns (from where it starts).
	 *
	 * @param width     1 for a lane to a door, 2 for a main street
	 * @param joins     stop where it meets a road already laid
	 * @param lampEvery a lamp beside it every this many blocks, or 0 for none
	 * @return true if it was planned
	 */
	public boolean planStreet(String key, List<int[]> cols, int width, boolean joins, int lampEvery) {
		if (planned.contains(key) || todo.size() >= MAX_PENDING) {
			return false;
		}
		planned.add(key);
		todo.addAll(steps(key, cols, width, joins, lampEvery));
		return true;
	}

	/**
	 * Plans this village's half of a trail, from where it leaves the village outward, with a signpost
	 * at the start.
	 *
	 * @param sign the signpost's words ("Saltmere\n420 blocks"), or null for none
	 */
	public boolean planTrail(String key, List<int[]> cols, int width, @Nullable String sign) {
		if (planned.contains(key) || trail.size() >= MAX_TRAIL || cols.isEmpty()) {
			planned.add(key);
			return false;
		}
		planned.add(key);
		List<Step> steps = steps(key, cols, width, false, LAMP_EVERY);
		if (sign != null) {
			int[] a = cols.get(0);
			int[] b = cols.get(Math.min(cols.size() - 1, 4));
			int[] side = side(b[0] - a[0], b[1] - a[1]);
			Step s = Step.of(a[0] - side[0], a[1] - side[1], Kind.SIGN, key, false);
			s.text = sign;
			s.yaw = yaw(b[0] - a[0], b[1] - a[1]);
			steps.add(0, s);
		}
		trail.addAll(steps);
		return true;
	}

	/** The steps for a road: its columns, widened to one side, with lamps beside it now and then. */
	static List<Step> steps(String key, List<int[]> cols, int width, boolean joins, int lampEvery) {
		List<Step> out = new ArrayList<>();
		Set<Long> used = new HashSet<>();
		for (int[] c : cols) {
			used.add(col(c[0], c[1]));
		}
		Set<Long> placed = new HashSet<>();
		for (int i = 0; i < cols.size(); i++) {
			int[] c = cols.get(i);
			int[] a = cols.get(Math.max(0, i - 2));
			int[] b = cols.get(Math.min(cols.size() - 1, i + 2));
			int[] side = side(b[0] - a[0], b[1] - a[1]);
			if (placed.add(col(c[0], c[1]))) {
				out.add(Step.of(c[0], c[1], Kind.PATH, key, joins && i >= OWN_STEPS));
			}
			for (int k = 1; k < width; k++) {
				int sx = c[0] + side[0] * k;
				int sz = c[1] + side[1] * k;
				if (placed.add(col(sx, sz))) {
					out.add(Step.of(sx, sz, Kind.PATH, key, false));
				}
			}
			if (lampEvery > 0 && i > 3 && i % lampEvery == 0 && i < cols.size() - 3) {
				int lx = c[0] + side[0] * width;
				int lz = c[1] + side[1] * width;
				if (!used.contains(col(lx, lz)) && placed.add(col(lx, lz))) {
					out.add(Step.of(lx, lz, Kind.LAMP, key, false));
				}
			}
		}
		return out;
	}

	/** The column to the right of a heading, along an axis. */
	static int[] side(int dx, int dz) {
		if (dx == 0 && dz == 0) {
			return new int[]{1, 0};
		}
		if (Math.abs(dx) >= Math.abs(dz)) {
			return new int[]{0, dx > 0 ? 1 : -1};
		}
		return new int[]{dz > 0 ? -1 : 1, 0};
	}

	private static long col(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}

	/** Minecraft yaw (degrees; 0 faces south, 90 west) for a heading. */
	static float yaw(double ux, double uz) {
		return (float) Math.toDegrees(Math.atan2(-ux, uz));
	}

	/** Columns from one point to another, each touching the last along a side, so it can be walked. */
	public static List<int[]> line(int x0, int z0, int x1, int z1) {
		List<int[]> out = new ArrayList<>();
		long ddx = x1 - x0;
		long ddz = z1 - z0;
		int sx = Long.signum(ddx);
		int sz = Long.signum(ddz);
		int x = x0;
		int z = z0;
		out.add(new int[]{x, z});
		while (x != x1 || z != z1) {
			if (x == x1) {
				z += sz;
			} else if (z == z1) {
				x += sx;
			} else {
				// step along whichever axis keeps closer to the straight line
				long offX = Math.abs((x + sx - x0) * ddz - (z - z0) * ddx);
				long offZ = Math.abs((x - x0) * ddz - (z + sz - z0) * ddx);
				if (offX <= offZ) {
					x += sx;
				} else {
					z += sz;
				}
			}
			out.add(new int[]{x, z});
		}
		return out;
	}
}
