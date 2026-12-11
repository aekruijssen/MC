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

	/** Working side by side at the same craft: a little closer each hour. */
	public static void workTogether(Relationship r, float compatibility, float hours) {
		r.addFamiliarity(1f * hours);
		r.addAffinity((0.6f + 0.8f * compatibility) * hours);
	}

	/** Facing danger together builds trust. */
	public static void sharedHardship(Relationship r, float hours) {
		r.addTrust(2f * hours);
		r.addAffinity(0.8f * hours);
	}

	/** Chance (0..1) that an hour of company ends in a quarrel: hot tempers and bad chemistry. */
	public static float quarrelChance(Personality owner, float compatibility, boolean rivals, float hours) {
		float temper = -owner.get(Axis.TEMPER); // positive = volatile
		float c = 0.01f + 0.06f * Math.max(0f, temper) + 0.05f * Math.max(0f, -compatibility) + (rivals ? 0.05f : 0f);
		if (compatibility > 0.3f && !rivals) {
			c *= 0.2f;
		}
		return Math.max(0f, Math.min(0.9f, c * hours));
	}

	/** A quarrel: both think less of each other. */
	public static void quarrel(Relationship r, Set<Trait> ownerTraits) {
		r.addAffinity(ownerTraits.contains(Trait.FORGIVING) ? -4f : -8f);
		r.addTrust(-4f);
	}

	/**
	 * Chance (0..1) that an hour together ends with one of them making up after a falling-out: the
	 * forgiving and the warm reach out, the grudge-holder hardly ever does, and a fresh wound is
	 * harder to mend than an old one.
	 *
	 * @param daysSince days since they fell out
	 */
	public static float reconcileChance(Personality owner, Set<Trait> traits, float compatibility, int daysSince, float hours) {
		if (daysSince < 1) {
			return 0f;
		}
		float c = 0.02f + 0.04f * Math.max(0f, owner.get(Axis.WARMTH)) + 0.02f * Math.max(0f, compatibility) + 0.004f * Math.min(15, daysSince);
		if (traits.contains(Trait.FORGIVING)) {
			c *= 3f;
		}
		if (traits.contains(Trait.GRUDGE_HOLDER)) {
			c *= 0.1f;
		}
		return Math.max(0f, Math.min(0.9f, c * hours));
	}

	/** Making up: warmth and trust come back, though not all the way. */
	public static void reconcile(Relationship r) {
		r.addAffinity(Math.max(12f, -r.affinity * 0.6f));
		r.addTrust(6f);
	}

	/** Courting: extra warmth when they get on (both ways checked by the caller). */
	public static void court(Relationship r, float compatibility, float hours) {
		if (compatibility > -0.2f) {
			r.addAffinity((1.5f + 2f * compatibility) * hours);
			r.addFamiliarity(1f * hours);
		}
	}

	/** Both care enough about each other to become partners. */
	public static final float PARTNER_AFFINITY = 60f;

	public static boolean readyToPartner(Relationship aToB, Relationship bToA) {
		return aToB.affinity >= PARTNER_AFFINITY && bToA.affinity >= PARTNER_AFFINITY
				&& aToB.trust >= 40f && bToA.trust >= 40f && !aToB.isFamily() && !bToA.isFamily();
	}
}
