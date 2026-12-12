package akru.villagers.village.build;

import java.util.ArrayList;
import java.util.List;

/**
 * A wall round a village: a ring just outside everything the village has built, with towers at the
 * corners and along the way, and gates where the roads go out. Which villages want one, and the
 * order it goes up in. Pure.
 */
public final class Walls {
	/** Blocks between the outermost house and the wall. */
	public static final int MARGIN = 4;
	/** The furthest a wall runs from the village's middle, in each direction. */
	public static final int MAX_HALF = 72;
	/** Every this many blocks along the wall, a tower. */
	public static final int TOWER_EVERY = 12;
	/** A village of at least this many wants a wall, raided or not. */
	public static final int TOWN = 20;
	/** A village raided within this many days wants a wall, if it has people enough to build it. */
	public static final int RAID_MEMORY = 120;
	public static final int RAIDED_TOWN = 10;
	/** Stone (or wood, for a palisade) the village needs in store to begin. */
	public static final double START_STOCK = 40;
	/** Stone or wood a stretch of wall costs. */
	public static final double PER_COLUMN = 0.5;
	/** Stretches of wall built in a day. */
	public static final int PER_DAY = 24;

	private Walls() {
	}

	/** The ring the wall follows. */
	public record Ring(int minX, int minZ, int maxX, int maxZ) {
		public int length() {
			return 2 * (maxX - minX) + 2 * (maxZ - minZ);
		}

		/** True if (x, z) lies inside the ring (not on it). */
		public boolean inside(int x, int z) {
			return x > minX && x < maxX && z > minZ && z < maxZ;
		}
	}

	/**
	 * The ring round these boxes ({minX, minZ, maxX, maxZ} each), {@link #MARGIN} out, kept within
	 * {@link #MAX_HALF} of the middle.
	 */
	public static Ring around(int cx, int cz, List<int[]> boxes) {
		int minX = cx - 16, minZ = cz - 16, maxX = cx + 16, maxZ = cz + 16;
		for (int[] b : boxes) {
			minX = Math.min(minX, b[0]);
			minZ = Math.min(minZ, b[1]);
			maxX = Math.max(maxX, b[2]);
			maxZ = Math.max(maxZ, b[3]);
		}
		return new Ring(Math.max(cx - MAX_HALF, minX - MARGIN), Math.max(cz - MAX_HALF, minZ - MARGIN),
				Math.min(cx + MAX_HALF, maxX + MARGIN), Math.min(cz + MAX_HALF, maxZ + MARGIN));
	}

	/** The stretches of wall in the order they go up: round the ring from the north-west corner, clockwise. */
	public static List<int[]> columns(Ring r) {
		List<int[]> out = new ArrayList<>(r.length());
		for (int x = r.minX; x < r.maxX; x++) {
			out.add(new int[]{x, r.minZ});
		}
		for (int z = r.minZ; z < r.maxZ; z++) {
			out.add(new int[]{r.maxX, z});
		}
		for (int x = r.maxX; x > r.minX; x--) {
			out.add(new int[]{x, r.maxZ});
		}
		for (int z = r.maxZ; z > r.minZ; z--) {
			out.add(new int[]{r.minX, z});
		}
		return out;
	}

	/** True where a tower stands: the corners, and every {@link #TOWER_EVERY} blocks along. */
	public static boolean tower(Ring r, int x, int z) {
		boolean cornerX = x == r.minX || x == r.maxX;
		boolean cornerZ = z == r.minZ || z == r.maxZ;
		if (cornerX && cornerZ) {
			return true;
		}
		int along = cornerX ? z - r.minZ : x - r.minX;
		return along % TOWER_EVERY == 0;
	}

	/**
	 * Whether a village wants a wall: a town, or a village raided lately with people enough, that
	 * has the stone or wood in store. Martial villages want one sooner.
	 */
	public static boolean wanted(int people, int daysSinceRaid, float martial, double stock) {
		if (stock < START_STOCK) {
			return false;
		}
		double town = TOWN * (1.25 - martial * 0.5); // a martial village (1) at 15, a peaceable one (0) at 25
		return people >= town || (daysSinceRaid <= RAID_MEMORY && people >= RAIDED_TOWN);
	}

	/** Palisades of logs where the woods are thick; stone walls elsewhere. */
	public static boolean palisade(String style) {
		return switch (style) {
			case "taiga", "jungle", "swamp", "savanna" -> true;
			default -> false;
		};
	}
}
