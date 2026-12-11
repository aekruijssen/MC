package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The roads a village lays, a block at a time: a path from each new building's door to the centre
 * (it stops where it meets a road already there), and a trail out toward each village it knows by
 * land, with a signpost where it leaves and a lamp now and then along the way. Pure: plans the
 * steps; the game lays them as builders reach them. Saved with the village.
 */
public final class Roads {
	/** How far a trail toward another village runs out from the centre. */
	public static final int REACH = 80;
	/** Where the trail starts, out from the centre (the village's own paths cover the middle). */
	public static final int EDGE = 20;
	/** A lamp beside the trail every this many blocks. */
	public static final int LAMP_EVERY = 16;
	/** A door path longer than this isn't laid: the building is out in the fields. */
	public static final int MAX_DOOR_PATH = 48;
	/** Steps waiting at most, so a village with many roads doesn't plan forever. */
	public static final int MAX_PENDING = 800;

	public enum Kind { PATH, LAMP, SIGN }

	/** One thing to lay: a path block, a lamp post or a signpost, at a column. */
	public static final class Step {
		public int x;
		public int z;
		public Kind kind = Kind.PATH;
		/** Which road it's part of ("door:12,40", "to:3"). */
		public String road = "";
		/** A door path stops when it meets a road already laid. */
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

	public List<Step> todo = new ArrayList<>();
	public Set<String> planned = new LinkedHashSet<>();
	/** Blocks laid so far. */
	public int laid;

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

	/** It met a road already there: the rest of this path needn't be laid. */
	public void joined(String road) {
		todo.removeIf(s -> s.road.equals(road));
	}

	/**
	 * Plans a path from the door to the centre, once per building.
	 *
	 * @return true if it was planned now
	 */
	public boolean planDoor(int doorX, int doorZ, int cx, int cz) {
		String key = "door:" + doorX + "," + doorZ;
		if (planned.contains(key) || todo.size() >= MAX_PENDING) {
			return false;
		}
		planned.add(key);
		List<int[]> line = line(doorX, doorZ, cx, cz);
		if (line.size() > MAX_DOOR_PATH) {
			return false;
		}
		for (int[] c : line) {
			if (Math.abs(c[0] - cx) <= 2 && Math.abs(c[1] - cz) <= 2) {
				break; // the centre is the village's own
			}
			todo.add(Step.of(c[0], c[1], Kind.PATH, key, true));
		}
		return true;
	}

	/**
	 * Plans a trail toward another village, once per village: from the edge of this one out to
	 * {@link #REACH} blocks (or halfway, if it's nearer), with a signpost at the start and lamps along it.
	 *
	 * @param name     the other village, for the signpost
	 * @param distance how far it is, for the signpost
	 */
	public boolean planTrail(int otherId, String name, int cx, int cz, int ox, int oz, int distance) {
		String key = "to:" + otherId;
		if (planned.contains(key) || todo.size() >= MAX_PENDING) {
			return false;
		}
		planned.add(key);
		double dx = ox - cx;
		double dz = oz - cz;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < EDGE * 2) {
			return false;
		}
		double ux = dx / len;
		double uz = dz / len;
		int reach = (int) Math.min(REACH, len / 2);
		int sx = (int) Math.round(cx + ux * EDGE);
		int sz = (int) Math.round(cz + uz * EDGE);
		int ex = (int) Math.round(cx + ux * reach);
		int ez = (int) Math.round(cz + uz * reach);
		// beside the trail: one block to its right
		int px = (int) Math.round(-uz);
		int pz = (int) Math.round(ux);
		if (px == 0 && pz == 0) {
			px = 1;
		}
		Step sign = Step.of(sx + px, sz + pz, Kind.SIGN, key, false);
		sign.text = name + "\n" + distance + " blocks";
		sign.yaw = yaw(ux, uz);
		todo.add(sign);
		List<int[]> line = line(sx, sz, ex, ez);
		for (int i = 0; i < line.size(); i++) {
			int[] c = line.get(i);
			todo.add(Step.of(c[0], c[1], Kind.PATH, key, false));
			if (i > 0 && i % LAMP_EVERY == 0) {
				todo.add(Step.of(c[0] + px, c[1] + pz, Kind.LAMP, key, false));
			}
		}
		return true;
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
