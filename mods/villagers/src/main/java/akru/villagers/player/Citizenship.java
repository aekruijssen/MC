package akru.villagers.player;

import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Ref;
import akru.villagers.world.Relation;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Who a village takes in as one of its own, and what belonging means for how other villages see
 * you. Pure.
 */
public final class Citizenship {
	private Citizenship() {
	}

	/** Days lived in the village a newcomer needs, before the outsiders policy and government adjust it. */
	public static final int BASE_DAYS = 10;
	/** A citizen counts for this much more in their own village. */
	public static final double BELONGING = 10;
	/** How villages see a citizen of a village they're at war with, raiding, or embargoing, or allied to. */
	public static final double AT_WAR = -30;
	public static final double SKIRMISHING = -15;
	public static final double EMBARGOED = -8;
	public static final double ALLIED = 8;
	/** Ref ids of players start with this, so they're never mistaken for villagers. */
	public static final String PLAYER = "player:";

	/** What a village asks of someone who wants to belong. */
	public record Rules(double standing, int days, String note) {
	}

	public static Rules rules(GovernmentType type, float outsidersPolicy) {
		double open = Math.max(0, Math.min(100, outsidersPolicy)) / 100.0;
		double days = BASE_DAYS * (1.5 - open); // 15 days when closed, 5 when wide open
		double standing = Reputation.Tier.WELCOME.from;
		String note = "";
		switch (type) {
			case ELDER_COUNCIL -> {
				days *= 1.5;
				note = "The elders take their time over newcomers.";
			}
			case HEREDITARY_CHIEF -> {
				standing = Reputation.Tier.FRIEND.from;
				note = "The chief takes in only proven friends.";
			}
			case THEOCRACY -> {
				standing = Reputation.Tier.FRIEND.from;
				note = "The faithful take in only those they trust.";
			}
			case STRONGMAN -> {
				days *= 0.5;
				note = "Anyone useful is welcome under the Warden.";
			}
			case GUILD_OLIGARCHY -> note = "The guilds welcome those who trade fairly.";
			case ELECTED_MAYOR -> note = "Citizens vote for the mayor, and may stand themselves.";
		}
		return new Rules(standing, (int) Math.max(1, Math.round(days)), note);
	}

	public record Verdict(boolean ok, String reason) {
	}

	/**
	 * Whether a player may become a citizen. {@code homeName} is the village they already belong to,
	 * if any; {@code atWar} is whether that village is at war with this one.
	 */
	public static Verdict apply(Rules r, double standing, int daysLived, @Nullable String homeName, boolean atWar, boolean already) {
		if (already) {
			return new Verdict(false, "You're already one of us.");
		}
		if (atWar) {
			return new Verdict(false, "We're at war with " + homeName + ". Not while you're one of theirs.");
		}
		if (homeName != null) {
			return new Verdict(false, "You belong to " + homeName + ". Give that up first (/villagers citizenship leave).");
		}
		if (standing < r.standing()) {
			return new Verdict(false, "We don't know you well enough yet (you're " + Reputation.Tier.of(standing).displayName().toLowerCase()
					+ " here; we ask that you be " + Reputation.Tier.of(r.standing()).displayName().toLowerCase() + ").");
		}
		if (daysLived < r.days()) {
			int more = r.days() - daysLived;
			return new Verdict(false, "Live among us a while longer (" + more + " more day" + (more == 1 ? "" : "s") + ").");
		}
		return new Verdict(true, "Welcome. You're one of us now.");
	}

	/**
	 * How a village's view of a citizen of another village shifts with how the two villages stand
	 * ({@code relation} may be null if they don't know each other). In their own village, a citizen
	 * gains {@link #BELONGING}.
	 */
	public static double adjust(boolean home, @Nullable Relation relation) {
		if (home) {
			return BELONGING;
		}
		if (relation == null) {
			return 0;
		}
		double d = switch (relation.status) {
			case WAR -> AT_WAR;
			case SKIRMISHES -> SKIRMISHING;
			case EMBARGO -> EMBARGOED;
			default -> 0;
		};
		if (relation.treaties.contains(Relation.Treaty.ALLIANCE)) {
			d += ALLIED;
		}
		return d;
	}

	public static Ref ref(UUID player, String name) {
		return new Ref(PLAYER + player, name);
	}

	public static boolean isPlayer(@Nullable Ref r) {
		return r != null && r.id != null && r.id.startsWith(PLAYER);
	}

	@Nullable
	public static UUID player(@Nullable Ref r) {
		if (!isPlayer(r)) {
			return null;
		}
		try {
			return UUID.fromString(r.id.substring(PLAYER.length()));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
