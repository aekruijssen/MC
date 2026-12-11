package akru.villagers.player;

import akru.villagers.village.society.Governance;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a player who leads a village may do, and how the village takes it: each policy can be moved
 * once a season by up to {@link #MAX_STEP}, one law can be made or undone a season, and each choice
 * raises or lowers the leadership's legitimacy. Pure; saved with the village.
 */
public final class Office {
	public static final float MAX_STEP = 25;
	/** Legitimacy lost per point the levy rises, and gained per point it falls. */
	public static final float LEVY_UP = 0.2f;
	public static final float LEVY_DOWN = 0.1f;
	/** Legitimacy gained per point spent on festivals, lost per point cut. */
	public static final float FESTIVALS = 0.1f;
	/** Every new law unsettles people a little; undoing one they're used to too. */
	public static final float LAW = 2f;
	/** A player in office who falls below this standing is turned out. */
	public static final double TURNED_OUT = Reputation.Tier.STRANGER.from;

	/** Policy id -> season index it was last changed in. */
	public Map<String, Long> changed = new LinkedHashMap<>();
	/** Season index a law was last made or undone in. */
	public long lawSeason = Long.MIN_VALUE;

	public record Change(boolean ok, float to, float legitimacy, String message) {
	}

	/** Moving {@code policy} from {@code from} towards {@code wanted} in season {@code season}. */
	public Change policy(Governance.Policy policy, float from, float wanted, long season) {
		Long last = changed.get(policy.id());
		if (last != null && last == season) {
			return new Change(false, from, 0, policy.displayName() + " was changed this season already; the village needs time to get used to it.");
		}
		wanted = Math.max(0, Math.min(100, wanted));
		float to = Math.max(from - MAX_STEP, Math.min(from + MAX_STEP, wanted));
		if (Math.abs(to - from) < 0.5f) {
			return new Change(false, from, 0, policy.displayName() + " is already " + Math.round(from) + ".");
		}
		float d = to - from;
		float legitimacy = switch (policy) {
			case TAXES -> d > 0 ? -d * LEVY_UP : -d * LEVY_DOWN;
			case FESTIVALS -> d * FESTIVALS;
			default -> 0;
		};
		changed.put(policy.id(), season);
		String how = (d > 0 ? "raised " : "lowered ") + policy.displayName().toLowerCase() + " to " + Math.round(to)
				+ (to != wanted ? " (as far as one season allows)" : "");
		return new Change(true, to, legitimacy, how);
	}

	public record LawChange(boolean ok, float legitimacy, String message) {
	}

	public LawChange law(long season) {
		if (lawSeason == season) {
			return new LawChange(false, 0, "One law a season is as much as the village will take.");
		}
		lawSeason = season;
		return new LawChange(true, -LAW, "");
	}
}
