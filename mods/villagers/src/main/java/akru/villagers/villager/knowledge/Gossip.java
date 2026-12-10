package akru.villagers.villager.knowledge;

import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.social.Relationship;

import java.util.Set;

/** When villagers pass on what they know, and how rumours about players change minds. */
public final class Gossip {
	/** Below this familiarity, villagers don't share much. */
	public static final float MIN_FAMILIARITY = 10f;
	/** How much one rumour about a player moves a listener's feelings (times its sentiment). */
	public static final float RUMOUR_AFFINITY = 6f;

	private Gossip() {
	}

	/** Chance (0..1) of passing something on during {@code hours} together. */
	public static float shareChance(Relationship tellerToListener, Set<Trait> tellerTraits, float hours) {
		if (tellerToListener.familiarity < MIN_FAMILIARITY || tellerToListener.affinity < -20f) {
			return 0f;
		}
		float c = 0.25f * hours * (0.5f + tellerToListener.trust / 100f);
		if (tellerTraits.contains(Trait.GOSSIP)) {
			c *= 2.5f;
		}
		return Math.min(0.95f, c);
	}

	/** How a rumour about a player changes the listener's feelings toward that player. */
	public static void hearAboutPlayer(Relationship listenerToPlayer, Fact rumour, Set<Trait> listenerTraits) {
		float d = RUMOUR_AFFINITY * rumour.sentiment();
		if (d < 0 && listenerTraits.contains(Trait.FORGIVING)) {
			d *= 0.5f;
		}
		if (d < 0 && listenerTraits.contains(Trait.GRUDGE_HOLDER)) {
			d *= 1.5f;
		}
		listenerToPlayer.addAffinity(d);
		listenerToPlayer.addTrust(d * 0.6f);
	}
}
