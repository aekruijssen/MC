package akru.villagers.villager.social;

import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;

import java.util.Random;
import java.util.Set;

/** How two villagers get on. */
public final class SocialLogic {
	/** Familiarity gained per encounter. */
	public static final float FAMILIARITY_PER_MEETING = 2f;
	/** Affinity change per encounter at full compatibility. */
	public static final float AFFINITY_PER_MEETING = 3f;

	private SocialLogic() {
	}

	/**
	 * Compatibility -1..1. Warm people get on with most; similar outlooks (curiosity, temper) help;
	 * two volatile people clash; the honest distrust schemers; gossips enjoy each other.
	 */
	public static float compatibility(Personality a, Set<Trait> ta, Personality b, Set<Trait> tb) {
		float c = 0.25f * (a.get(Axis.WARMTH) + b.get(Axis.WARMTH));
		c += 0.2f * (1f - Math.abs(a.get(Axis.CURIOSITY) - b.get(Axis.CURIOSITY))) - 0.1f;
		c += 0.15f * (1f - Math.abs(a.get(Axis.TEMPER) - b.get(Axis.TEMPER))) - 0.075f;
		if (a.get(Axis.TEMPER) < -0.4f && b.get(Axis.TEMPER) < -0.4f) {
			c -= 0.25f;
		}
		if ((ta.contains(Trait.HONEST) && tb.contains(Trait.SCHEMER)) || (ta.contains(Trait.SCHEMER) && tb.contains(Trait.HONEST))) {
			c -= 0.5f;
		}
		if (ta.contains(Trait.GOSSIP) && tb.contains(Trait.GOSSIP)) {
			c += 0.3f;
		}
		return Math.max(-1f, Math.min(1f, c));
	}

	/** One encounter (an hour of company): updates how {@code r}'s owner feels about the other. */
	public static void meet(Relationship r, float compatibility, Set<Trait> ownerTraits, Random random) {
		meet(r, compatibility, ownerTraits, random, 1f);
	}

	/** Company for {@code hours}: effects scale with time spent together. */
	public static void meet(Relationship r, float compatibility, Set<Trait> ownerTraits, Random random, float hours) {
		float fam = FAMILIARITY_PER_MEETING * hours * (ownerTraits.contains(Trait.GOSSIP) ? 1.5f : 1f);
		r.addFamiliarity(fam);
		float noise = (float) random.nextGaussian() * 1.5f * (float) Math.sqrt(hours);
		r.addAffinity(AFFINITY_PER_MEETING * compatibility * hours + noise);
		// trust slowly follows affinity
		float target = 30f + r.affinity * 0.6f;
		r.addTrust((target - r.trust) * Math.min(1f, 0.05f * hours));
	}
}
