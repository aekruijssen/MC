package akru.villagers.world;

import java.util.function.BiPredicate;

/**
 * Steering a boat to a point across water: head straight for it, and when land is ahead, try
 * turning a little either way, then more. Yaw is Minecraft's (degrees; 0 is south, 90 west). Pure.
 */
public final class Sailing {
	/** Blocks a tick at full sail. */
	public static final double SPEED = 0.22;
	/** Degrees the boat can turn in a tick. */
	public static final float TURN = 6f;
	/** How far ahead to look for land. */
	public static final int LOOKAHEAD = 3;
	/** Close enough to have arrived. */
	public static final double ARRIVED = 4;

	private Sailing() {
	}

	/** The heading straight for the target. */
	public static float bearing(double x, double z, double tx, double tz) {
		return (float) Math.toDegrees(Math.atan2(-(tx - x), tz - z));
	}

	/**
	 * The heading to steer for: the bearing if the water's open that way, else the nearest turn off
	 * it (by 30 degrees at a time, up to 120 each side) that is. Returns NaN if every way is blocked.
	 *
	 * @param water whether the column at (x, z) is open water
	 */
	public static float steer(double x, double z, double tx, double tz, BiPredicate<Integer, Integer> water) {
		float bearing = bearing(x, z, tx, tz);
		for (int off = 0; off <= 120; off += 30) {
			for (int side : off == 0 ? new int[]{1} : new int[]{1, -1}) {
				float h = bearing + side * off;
				if (clear(x, z, h, water)) {
					return wrap(h);
				}
			}
		}
		return Float.NaN;
	}

	static boolean clear(double x, double z, float heading, BiPredicate<Integer, Integer> water) {
		double fx = -Math.sin(Math.toRadians(heading));
		double fz = Math.cos(Math.toRadians(heading));
		for (int d = 1; d <= LOOKAHEAD; d++) {
			if (!water.test((int) Math.floor(x + fx * d), (int) Math.floor(z + fz * d))) {
				return false;
			}
		}
		return true;
	}

	/** Turns from the current yaw toward the wanted one, by at most {@link #TURN}. */
	public static float turn(float yaw, float want) {
		float diff = wrap(want - yaw);
		return wrap(yaw + Math.max(-TURN, Math.min(TURN, diff)));
	}

	/** The velocity for a heading: {x, z}. */
	public static double[] velocity(float heading, double speed) {
		return new double[]{-Math.sin(Math.toRadians(heading)) * speed, Math.cos(Math.toRadians(heading)) * speed};
	}

	static float wrap(float deg) {
		float d = deg % 360f;
		if (d >= 180f) {
			d -= 360f;
		}
		if (d < -180f) {
			d += 360f;
		}
		return d;
	}
}
