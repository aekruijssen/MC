package akru.villagers.village;

/**
 * Who moves in and who leaves. Pure: chances from how the village is doing and how a villager feels.
 * Prosperous, happy, safe villages with spare beds draw newcomers; villagers who stay unhappy for a
 * long time, with little to hold them, move away.
 */
public final class Migration {
	/** Days of unhappiness before a villager starts thinking of leaving. */
	public static final int UNHAPPY_DAYS = 10;
	/** At most one arrival and one departure per village in this many days. */
	public static final int COOLDOWN_DAYS = 5;

	private Migration() {
	}

	/**
	 * 0..1: how much the village draws newcomers.
	 *
	 * @param outsiders the Welcome for outsiders policy, 0..100
	 * @param openness  the culture's openness to outsiders, 0..1
	 */
	public static double attractiveness(float prosperity, float happiness, float safety, double foodDays, float outsiders, float openness) {
		double a = prosperity / 100.0 * 0.35 + happiness / 100.0 * 0.3 + safety / 100.0 * 0.2 + Math.min(1, foodDays / 30.0) * 0.15;
		a *= 0.5 + outsiders / 100.0 * 0.5;
		a *= 0.6 + openness * 0.4;
		return Math.max(0, Math.min(1, a));
	}

	/** Chance per day that someone arrives. Needs a free bed; slows down as the village grows large. */
	/** Attractiveness a village needs to draw newcomers at all (an ordinary village scores about 0.35). */
	public static final double DRAWS = 0.2;

	public static double arrivalChance(double attractiveness, int freeBeds, int population) {
		if (freeBeds <= 0 || attractiveness < DRAWS) {
			return 0;
		}
		double c = 0.08 * Math.pow((attractiveness - DRAWS) / (1 - DRAWS), 1.2) * Math.min(1, freeBeds / 2.0);
		if (population > 40) {
			c *= 40.0 / population;
		}
		return c;
	}

	/** Chance per day that an unhappy villager leaves. Family, friends and office hold people back. */
	public static double leaveChance(int unhappyDays, int familyHere, int friendsHere, boolean leader, boolean child) {
		if (unhappyDays < UNHAPPY_DAYS || child) {
			return 0;
		}
		double c = 0.02 * Math.pow(unhappyDays - UNHAPPY_DAYS + 1, 0.7);
		if (familyHere > 0) {
			c *= 0.35;
		}
		if (friendsHere >= 3) {
			c *= 0.6;
		}
		if (leader) {
			c *= 0.2;
		}
		return Math.min(0.25, c);
	}
}
