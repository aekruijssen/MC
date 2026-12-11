package akru.villagers.world;

/**
 * Who comes and goes on the ways between villages, while someone is there to see: peddlers and
 * caravans on the land routes, boats on the sea routes. Busier where the villages trade more, quiet
 * between enemies, and never more than a few at once. Pure.
 */
public final class Traffic {
	public enum Kind {
		PEDDLER("Peddler"), CARAVAN("Caravan"), BOAT("Boat");

		private final String displayName;

		Kind(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	/** Travellers about a village at once, at most. */
	public static final int MAX_ACTIVE = 3;
	/** Chance a route sends someone by, each check (every ten seconds), with no trade at all. */
	public static final double BASE = 0.012;
	/** The most trade adds. */
	public static final double TRADE_BONUS = 0.03;
	/** Emeralds of trade in a season that make a route as busy as it gets. */
	public static final double BUSY_TRADE = 400;

	private Traffic() {
	}

	/**
	 * @param traded emeralds' worth traded between them this season
	 */
	public static double chance(Relation.Status status, double traded) {
		double c = BASE + TRADE_BONUS * Math.min(1, Math.max(0, traded) / BUSY_TRADE);
		return switch (status) {
			case WAR, SKIRMISHES -> 0;
			case EMBARGO -> c * 0.15;
			case TENSION -> c * 0.5;
			case PEACE -> c;
		};
	}

	/** By sea it's a boat; by land mostly a peddler on foot, sometimes a caravan with pack animals. */
	public static Kind kind(boolean sea, double roll) {
		if (sea) {
			return Kind.BOAT;
		}
		return roll < 0.3 ? Kind.CARAVAN : Kind.PEDDLER;
	}

	/** Coming in, or setting out (about half each). */
	public static boolean outbound(double roll) {
		return roll < 0.5;
	}

	/** A name over their head. */
	public static String name(Kind kind, boolean outbound, String other) {
		return kind.displayName() + (outbound ? " bound for " : " from ") + other;
	}
}
