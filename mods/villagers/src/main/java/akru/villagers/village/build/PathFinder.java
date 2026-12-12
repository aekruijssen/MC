package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Finds the way a road would really go, as the road mods and settlement generators do (A* over the
 * land): it costs more to climb, more again to bridge water, less to follow a road already there,
 * and a little to cross the gentle rises of a smooth noise, so that roads wind with the land rather
 * than running ruler-straight. Pure: the land is read through {@link Terrain}.
 *
 * <p>Long roads are searched on a coarse lattice ({@link Options#step} blocks) and then rounded off
 * and filled in column by column, so a trail between villages hundreds of blocks apart is quick to find.
 */
public final class PathFinder {
	public static final int UNKNOWN = Integer.MIN_VALUE;

	public interface Terrain {
		/** Height of the ground (first free block above it), or {@link #UNKNOWN}. */
		int height(int x, int z);

		/** Open water (which needs a bridge). */
		boolean water(int x, int z);

		/** Can't be crossed at all: a building, a wall, a field. */
		boolean blocked(int x, int z);

		/** Already a road. */
		boolean road(int x, int z);
	}

	/**
	 * @param step       lattice spacing in blocks (1 for paths in a village, 4 for trails between them)
	 * @param slope      cost of climbing: added per block of length for each unit of slope squared
	 * @param water      cost per block of bridge
	 * @param roads      cost per block along a road already there, as a share of the usual
	 * @param wiggle     how much the noise bends the way (0 for none)
	 * @param noiseScale blocks across one rise of the noise
	 * @param maxNodes   give up after looking at this many places
	 * @param margin     how far outside the box between the ends it may wander
	 */
	public record Options(int step, double slope, double water, double roads, double wiggle, int noiseScale, int maxNodes, int margin, long seed) {
		/** A path within a village: block by block, around the buildings. */
		public static Options street(long seed) {
			return new Options(1, 6, 6, 0.4, 0.5, 8, 30_000, 16, seed);
		}

		/** A trail between villages: on a 4-block lattice, keeping to the contours. */
		public static Options trail(long seed) {
			return new Options(4, 14, 5, 0.5, 2.5, 32, 80_000, 96, seed);
		}
	}

	private PathFinder() {
	}

	/**
	 * Finds a way from one place to another, or to the first road it meets if {@code toRoad}.
	 *
	 * @return the columns from start to end, each touching the last along a side; null if there's no way
	 */
	@Nullable
	public static List<int[]> find(Terrain t, int sx, int sz, int ex, int ez, boolean toRoad, Options o) {
		int step = o.step();
		// snap the lattice to the start; the end is reached when we're within a step of it
		int minX = Math.min(sx, ex) - o.margin();
		int maxX = Math.max(sx, ex) + o.margin();
		int minZ = Math.min(sz, ez) - o.margin();
		int maxZ = Math.max(sz, ez) + o.margin();
		Map<Long, Node> nodes = new HashMap<>();
		PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
		int startH = t.height(sx, sz);
		if (startH == UNKNOWN) {
			return null;
		}
		Node start = new Node(sx, sz, startH, 0, null);
		start.f = heuristic(sx, sz, ex, ez);
		nodes.put(key(sx, sz), start);
		open.add(start);
		// on the coarse lattice, knight's moves too, so a trail can bend by less than 45 degrees
		int[][] moves = step == 1 ? KING : KING_AND_KNIGHT;
		// long trails search a little greedily so they're found quickly; lanes take the best way
		double greed = step == 1 ? 1.0 : 1 + 0.4 * o.wiggle();
		int seen = 0;
		Node end = null;
		while (!open.isEmpty()) {
			Node n = open.poll();
			if (n.closed) {
				continue;
			}
			n.closed = true;
			if (++seen > o.maxNodes()) {
				return null;
			}
			boolean there = Math.abs(n.x - ex) < step + (step > 1 ? 1 : 0) && Math.abs(n.z - ez) < step + (step > 1 ? 1 : 0);
			if (there || (toRoad && n != start && n.g > 3 && t.road(n.x, n.z))) {
				end = n;
				break;
			}
			for (int[] m : moves) {
				int x = n.x + m[0] * step;
				int z = n.z + m[1] * step;
				if (x < minX || x > maxX || z < minZ || z > maxZ) {
					continue;
				}
				boolean goal = Math.abs(x - ex) <= step / 2 && Math.abs(z - ez) <= step / 2;
				if (!goal && t.blocked(x, z)) {
					continue;
				}
				if (Math.abs(m[0]) + Math.abs(m[1]) > 2 && (t.blocked(n.x + m[0] * step / 2, n.z + m[1] * step / 2)
						|| t.height(n.x + m[0] * step / 2, n.z + m[1] * step / 2) == UNKNOWN)) {
					continue; // a long move mustn't jump over something in between
				}
				if (m[0] != 0 && m[1] != 0 && step == 1 && t.blocked(n.x + m[0], n.z) && t.blocked(n.x, n.z + m[1])) {
					continue; // can't squeeze between two corners
				}
				int h = t.height(x, z);
				if (h == UNKNOWN) {
					continue;
				}
				double len = step * Math.hypot(m[0], m[1]);
				double dh = Math.abs(h - n.h);
				double grade = dh / len;
				if (step == 1 ? dh > 1 : grade > 1.0) {
					continue; // a cliff
				}
				double cost = len * (1 + o.slope() * grade * grade);
				if (t.water(x, z)) {
					cost += o.water() * len;
				}
				if (t.road(x, z)) {
					cost *= o.roads();
				}
				cost *= 1 + o.wiggle() * smooth(o.seed(), x, z, o.noiseScale());
				double g = n.g + cost;
				long k = key(x, z);
				Node old = nodes.get(k);
				if (old != null && (old.closed || old.g <= g)) {
					continue;
				}
				Node next = new Node(x, z, h, g, n);
				next.f = g + greed * heuristic(x, z, ex, ez);
				nodes.put(k, next);
				open.add(next);
			}
		}
		if (end == null) {
			return null;
		}
		List<int[]> points = new ArrayList<>();
		for (Node n = end; n != null; n = n.parent) {
			points.add(new int[]{n.x, n.z});
		}
		Collections.reverse(points);
		if (step > 1) {
			if (!toRoad) {
				points.add(new int[]{ex, ez});
			}
			points = meander(points, t, o.seed());
			points = round(points, 3);
		}
		return columns(points, t);
	}

	private static final int[][] KING = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
	private static final int[][] KING_AND_KNIGHT = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
			{2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

	private static double heuristic(int x, int z, int ex, int ez) {
		return Math.hypot(ex - x, ez - z);
	}

	private static long key(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}

	/** How far a trail sways to either side, and over how long. */
	static final double SWAY = 5;
	static final int SWAY_LENGTH = 36;

	/**
	 * Sways a trail gently from side to side, as a road worn by feet does: each point is moved
	 * sideways by a smooth noise along the way (none at the ends), unless that would put it on water
	 * or up a slope the found way kept off.
	 */
	static List<int[]> meander(List<int[]> pts, Terrain t, long seed) {
		if (pts.size() < 4) {
			return pts;
		}
		double total = 0;
		for (int i = 1; i < pts.size(); i++) {
			total += Math.hypot(pts.get(i)[0] - pts.get(i - 1)[0], pts.get(i)[1] - pts.get(i - 1)[1]);
		}
		List<int[]> out = new ArrayList<>();
		out.add(pts.get(0));
		double along = 0;
		for (int i = 1; i < pts.size() - 1; i++) {
			int[] p = pts.get(i);
			along += Math.hypot(p[0] - pts.get(i - 1)[0], p[1] - pts.get(i - 1)[1]);
			int[] a = pts.get(i - 1);
			int[] b = pts.get(i + 1);
			double dx = b[0] - a[0];
			double dz = b[1] - a[1];
			double len = Math.hypot(dx, dz);
			if (len == 0) {
				out.add(p);
				continue;
			}
			double taper = Math.min(1, Math.min(along, total - along) / 24);
			double sway = SWAY * taper * (2 * smooth(seed ^ 0x5DEECE66DL, (int) along, 0, SWAY_LENGTH) - 1) * 2;
			int x = (int) Math.round(p[0] - dz / len * sway);
			int z = (int) Math.round(p[1] + dx / len * sway);
			int h = t.height(x, z);
			int h0 = t.height(p[0], p[1]);
			boolean ok = h != UNKNOWN && !t.blocked(x, z) && (!t.water(x, z) || t.water(p[0], p[1])) && Math.abs(h - h0) <= 2;
			out.add(ok ? new int[]{x, z} : p);
		}
		out.add(pts.get(pts.size() - 1));
		return out;
	}

	/** Rounds off the corners of a line of points (Chaikin's method), keeping the ends. */
	static List<int[]> round(List<int[]> pts, int times) {
		List<double[]> p = new ArrayList<>();
		for (int[] q : pts) {
			p.add(new double[]{q[0], q[1]});
		}
		for (int t = 0; t < times && p.size() > 2; t++) {
			List<double[]> r = new ArrayList<>();
			r.add(p.get(0));
			for (int i = 0; i < p.size() - 1; i++) {
				double[] a = p.get(i);
				double[] b = p.get(i + 1);
				r.add(new double[]{0.75 * a[0] + 0.25 * b[0], 0.75 * a[1] + 0.25 * b[1]});
				r.add(new double[]{0.25 * a[0] + 0.75 * b[0], 0.25 * a[1] + 0.75 * b[1]});
			}
			r.add(p.get(p.size() - 1));
			p = r;
		}
		List<int[]> out = new ArrayList<>();
		for (double[] q : p) {
			int[] c = {(int) Math.round(q[0]), (int) Math.round(q[1])};
			if (out.isEmpty() || out.get(out.size() - 1)[0] != c[0] || out.get(out.size() - 1)[1] != c[1]) {
				out.add(c);
			}
		}
		return out;
	}

	/**
	 * Fills in between the points so each column touches the last along a side (a road can be
	 * walked, not just seen). Where a diagonal step needs a corner, it takes whichever of the two
	 * isn't blocked.
	 */
	static List<int[]> columns(List<int[]> pts, Terrain t) {
		List<int[]> out = new ArrayList<>();
		for (int i = 0; i < pts.size(); i++) {
			int[] p = pts.get(i);
			if (i == 0) {
				out.add(p);
				continue;
			}
			int[] a = out.get(out.size() - 1);
			List<int[]> seg = Roads.line(a[0], a[1], p[0], p[1]);
			for (int j = 1; j < seg.size(); j++) {
				out.add(seg.get(j));
			}
		}
		// Roads.line is already 4-connected; swap a corner if it lands on something blocked
		for (int i = 1; i < out.size() - 1; i++) {
			int[] prev = out.get(i - 1);
			int[] c = out.get(i);
			int[] next = out.get(i + 1);
			if (t.blocked(c[0], c[1]) && prev[0] != next[0] && prev[1] != next[1]) {
				int[] other = c[0] == prev[0] ? new int[]{next[0], prev[1]} : new int[]{prev[0], next[1]};
				if (!t.blocked(other[0], other[1])) {
					out.set(i, other);
				}
			}
		}
		return out;
	}

	/** Smooth value noise in [0, 1], with rises about {@code scale} blocks across. */
	public static double smooth(long seed, int x, int z, int scale) {
		double fx = x / (double) scale;
		double fz = z / (double) scale;
		int ix = (int) Math.floor(fx);
		int iz = (int) Math.floor(fz);
		double tx = fx - ix;
		double tz = fz - iz;
		tx = tx * tx * (3 - 2 * tx);
		tz = tz * tz * (3 - 2 * tz);
		double a = Layout.noise(seed, ix, iz, 7);
		double b = Layout.noise(seed, ix + 1, iz, 7);
		double c = Layout.noise(seed, ix, iz + 1, 7);
		double d = Layout.noise(seed, ix + 1, iz + 1, 7);
		return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
	}

	private static final class Node {
		final int x;
		final int z;
		final int h;
		final double g;
		final Node parent;
		double f;
		boolean closed;

		Node(int x, int z, int h, double g, Node parent) {
			this.x = x;
			this.z = z;
			this.h = h;
			this.g = g;
			this.parent = parent;
		}
	}
}
