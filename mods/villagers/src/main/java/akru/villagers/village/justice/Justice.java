package akru.villagers.village.justice;

import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Laws;

import java.util.Random;

/**
 * Wrongdoing and what villages do about it, for players and villagers alike: what each offence costs
 * under each kind of government and its laws, how watchful a village is, who among its own people
 * turns to crime, and whether they're caught. Pure.
 */
public final class Justice {
	private Justice() {
	}

	public enum Offence {
		FELLING("Felling trees in the village's woods", 1, true),
		VANDALISM("Damaging the village", 3, true),
		THEFT("Theft", 4, true),
		BRAWL("Brawling", 2, true),
		ASSAULT("Attacking villagers", 6, false),
		MURDER("Murder", 30, false);

		private final String displayName;
		/** The usual fine, in emeralds. */
		public final int fine;
		/** Small enough to be forgiven once. */
		public final boolean minor;

		Offence(String displayName, int fine, boolean minor) {
			this.displayName = displayName;
			this.fine = fine;
			this.minor = minor;
		}

		public String displayName() {
			return displayName;
		}

		public String id() {
			return name().toLowerCase();
		}
	}

	/** Days a player has to pay a fine before they're declared an outlaw. */
	public static final int PAY_DAYS = 10;
	/** The most any one fine comes to. */
	public static final int MAX_FINE = 64;

	/**
	 * What a village decides for a player's offence.
	 *
	 * @param fine    emeralds owed
	 * @param outlaw  declared an outlaw at once (a killing, where there's no blood price)
	 * @param warning let off this time
	 */
	public record Sentence(int fine, boolean outlaw, boolean warning, String text) {
	}

	/** How hard each government comes down. */
	public static double severity(GovernmentType type) {
		return switch (type) {
			case ELDER_COUNCIL -> 0.8;
			case ELECTED_MAYOR, THEOCRACY -> 1.0;
			case GUILD_OLIGARCHY -> 1.2;
			case HEREDITARY_CHIEF -> 1.3;
			case STRONGMAN -> 1.5;
		};
	}

	/**
	 * @param priors  offences this player has already been sentenced for here
	 * @param citizen whether they're one of the village's own (guest right doesn't apply)
	 */
	public static Sentence sentence(Offence o, int priors, GovernmentType type, Laws laws, boolean citizen) {
		if (o.minor && priors == 0 && (o == Offence.FELLING || (laws.has(Laws.Effect.GUEST_RIGHT) && !citizen))) {
			return new Sentence(0, false, true, o == Offence.FELLING ? "Let off with a warning: the woods here are the village's."
					: "Let off with a warning, by guest right. Next time there'll be a fine.");
		}
		double fine = o.fine * severity(type) * (1 + 0.5 * priors);
		if (type == GovernmentType.GUILD_OLIGARCHY && (o == Offence.THEFT || o == Offence.VANDALISM)) {
			fine *= 1.5; // the guilds look after property
		}
		int f = (int) Math.min(MAX_FINE, Math.max(1, Math.round(fine)));
		if (o == Offence.MURDER) {
			if (laws.has(Laws.Effect.BLOOD_PRICE) && type != GovernmentType.STRONGMAN) {
				return new Sentence(f, false, false, "A blood price of " + f + " emeralds, by the old law. Pay it within " + PAY_DAYS + " days or be an outlaw.");
			}
			return new Sentence(Math.min(MAX_FINE, f * 2), true, false, "Declared an outlaw. Only " + Math.min(MAX_FINE, f * 2)
					+ " emeralds paid to the village will buy a pardon.");
		}
		String how = switch (type) {
			case THEOCRACY -> "A penance of " + f + " emeralds to the shrine";
			case GUILD_OLIGARCHY -> "The guilds fine you " + f + " emeralds";
			case STRONGMAN -> "The Warden fines you " + f + " emeralds";
			default -> "A fine of " + f + " emeralds";
		};
		return new Sentence(f, false, false, how + ". Pay it within " + PAY_DAYS + " days (/villagers justice pay) or be an outlaw.");
	}

	/**
	 * How watchful a village is, 0..1: its defence policy, its militia, a watchtower and a night watch
	 * law. Watchful villages catch more wrongdoers and have fewer.
	 */
	public static double watch(float defencePolicy, int militia, int people, boolean watchtower, Laws laws) {
		double w = 0.15 + defencePolicy / 100.0 * 0.25 + Math.min(0.2, people <= 0 ? 0 : militia / (double) people) + (watchtower ? 0.1 : 0)
				+ (laws.has(Laws.Effect.WATCH) ? 0.2 : 0);
		return Math.max(0, Math.min(0.9, w));
	}

	/** Base daily chance that any one grown villager does wrong. */
	public static final double VILLAGER_CRIME = 0.0015;

	/**
	 * The chance a grown villager steals or brawls today.
	 *
	 * @param mood   0..100
	 * @param hungry the village is short of food
	 * @param temper -1 volatile .. 1 calm
	 */
	public static double villagerChance(float mood, boolean hungry, boolean greedy, boolean schemer, boolean honest, float temper, double watch) {
		double p = VILLAGER_CRIME * (1 + Math.max(0, 50 - mood) / 25.0) * (hungry ? 2.5 : 1) * (greedy ? 1.8 : 1) * (schemer ? 2 : 1) * (honest ? 0.2 : 1)
				* (1 + Math.max(0, -temper) * 0.8) * (1 - watch * 0.5);
		return Math.max(0, p);
	}

	/** A villager's wrong is theft if they're hungry, greedy or scheming, else (more often if volatile) a brawl. */
	public static Offence villagerOffence(boolean hungry, boolean greedy, boolean schemer, float temper, Random random) {
		double theft = 0.4 + (hungry ? 0.3 : 0) + (greedy ? 0.2 : 0) + (schemer ? 0.2 : 0) - Math.max(0, -temper) * 0.3;
		return random.nextDouble() < theft ? Offence.THEFT : Offence.BRAWL;
	}

	public static boolean caught(double watch, Random random) {
		return random.nextDouble() < 0.3 + watch * 0.7;
	}

	/** What a village does to one of its own who's caught. */
	public enum Punishment {
		RESTITUTION("made to give it back and apologise"),
		FINE("fined"),
		PENANCE("set a penance at the shrine"),
		STOCKS("put in the stocks"),
		EXILE("exiled from the village");

		private final String text;

		Punishment(String text) {
			this.text = text;
		}

		public String text() {
			return text;
		}
	}

	/** Each government's way, harsher for those caught before. */
	public static Punishment punish(GovernmentType type, int priors) {
		if (priors >= 2 && (type == GovernmentType.HEREDITARY_CHIEF || type == GovernmentType.STRONGMAN)) {
			return Punishment.EXILE;
		}
		if (priors >= 3) {
			return Punishment.EXILE;
		}
		return switch (type) {
			case ELDER_COUNCIL -> Punishment.RESTITUTION;
			case THEOCRACY -> Punishment.PENANCE;
			case STRONGMAN, HEREDITARY_CHIEF -> Punishment.STOCKS;
			default -> Punishment.FINE;
		};
	}
}
