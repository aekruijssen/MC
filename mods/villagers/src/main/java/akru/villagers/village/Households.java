package akru.villagers.village;

import java.util.Random;

/**
 * The rules by which villages keep themselves going, day by day, whether or not anyone is there to
 * see: couples form, children are born, and settlers come to small and empty villages. Pure: see
 * {@link PopulationLife} for the game side.
 * <p>
 * A villager lives 28 seasons (840 days) and can have children for 16 of them (480 days), so for a
 * village to hold its own each couple needs two or three children in that time: about one in 200 to 250
 * days, in good times.
 */
public final class Households {
	/** A couple's chance of a child on a given day, in good times. */
	public static final double BIRTH_CHANCE = 0.008;
	/** Days between a couple's children, at least. */
	public static final int BIRTH_GAP_DAYS = 75;
	/** Children a couple has before they think the house full. */
	public static final int FULL_HOUSE = 4;
	/** An unpartnered grown villager's chance, each day, of pairing off with someone in the village. */
	public static final double COURTSHIP_CHANCE = 0.015;
	/** Liking two need for each other, at least, to become partners. */
	public static final float COURTSHIP_AFFINITY = 5;
	/** Below this many people a village draws settlers. */
	public static final int SMALL = 8;
	/** Days between parties of settlers, at least. */
	public static final int SETTLER_GAP_DAYS = 20;

	private Households() {
	}

	/**
	 * A couple's chance of a child today.
	 *
	 * @param foodDays days of food in the stores
	 * @param people   living members of the village
	 * @param beds     beds in the village (0 if not known)
	 * @param children the couple's children already
	 */
	public static double birthChance(double foodDays, int people, int beds, int children) {
		double food = foodDays < 3 ? 0.15 : foodDays < 10 ? 0.6 : 1;
		int room = beds <= 0 ? people + 4 : beds + 2; // a crowded house still makes room for a cradle or two
		double crowding = people >= room ? 0.25 : 1;
		double family = children >= FULL_HOUSE ? 0.2 : 1;
		return BIRTH_CHANCE * food * crowding * family;
	}

	/** A day's chance of a party of settlers coming to a village of this many people. */
	public static double settlerChance(int people, boolean abandoned, double foodDays) {
		if (people >= SMALL) {
			return 0;
		}
		double base = people == 0 ? (abandoned ? 0.02 : 0.03) : people < 4 ? 0.025 : 0.01;
		return base * (foodDays < 3 && people > 0 ? 0.5 : 1);
	}

	/** A party of settlers: a couple, sometimes with a child or two, sometimes a lone settler with a friend. */
	public record Party(int adults, int children, boolean couple) {
		public int size() {
			return adults + children;
		}
	}

	public static Party party(Random r) {
		double roll = r.nextDouble();
		if (roll < 0.55) {
			return new Party(2, r.nextInt(3), true);
		}
		if (roll < 0.8) {
			return new Party(2, 0, false);
		}
		return new Party(3, r.nextInt(2), true);
	}
}
