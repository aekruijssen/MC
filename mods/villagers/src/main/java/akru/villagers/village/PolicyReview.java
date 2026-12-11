package akru.villagers.village;

import akru.villagers.village.society.Governance;

import java.util.ArrayList;
import java.util.List;

/**
 * Each season the leader looks at how the village is doing and nudges its policies: lean stores mean
 * keeping more back and trading for food, attacks mean more spent on defence, a full village means
 * building, a restless one means feasts. A leader's temper shows: bold ones lean to defence, warm
 * ones to festivals and welcoming outsiders. Pure: circumstances in, changes out.
 */
public final class PolicyReview {
	/** Policies never move more than this in one season. */
	public static final float MAX_STEP = 10f;

	/**
	 * @param foodDays      days of food in store
	 * @param treasuryPer   emeralds in the treasury per villager
	 * @param daysSinceRaid days since monsters last killed someone (large if never)
	 * @param freeBeds      beds nobody sleeps in
	 * @param happiness     0..100
	 * @param legitimacy    0..100
	 * @param boldness      the leader's boldness, -1..1
	 * @param warmth        the leader's warmth, -1..1
	 */
	public record Situation(double foodDays, double treasuryPer, int daysSinceRaid, int freeBeds, float happiness, float legitimacy,
			float boldness, float warmth) {
	}

	/** One change: the policy, from, to, and why (for the chronicle). */
	public record Change(Governance.Policy policy, float from, float to, String why) {
	}

	private PolicyReview() {
	}

	public static List<Change> review(Governance g, Situation s) {
		List<Change> out = new ArrayList<>();
		// stores levy: keep more back when food is short, less when the stores are full
		if (s.foodDays() < 10) {
			move(g, Governance.Policy.TAXES, 80, out, "the stores ran low");
		} else if (s.foodDays() > 45) {
			move(g, Governance.Policy.TAXES, 30, out, "the stores are full");
		}
		// trade: buy food when hungry and there's money; open up when rich
		if (s.foodDays() < 10 && s.treasuryPer() > 1) {
			move(g, Governance.Policy.TRADE, 85, out, "food had to be bought");
		} else if (s.treasuryPer() < 0.5 && s.foodDays() > 20) {
			move(g, Governance.Policy.TRADE, 75, out, "the treasury was empty and there was surplus to sell");
		}
		// defence: after attacks, and by the leader's nature
		if (s.daysSinceRaid() < 60) {
			move(g, Governance.Policy.DEFENCE, 80 + s.boldness() * 15, out, "monsters had attacked");
		} else if (s.daysSinceRaid() > 360) {
			move(g, Governance.Policy.DEFENCE, 35 + s.boldness() * 20, out, "it has been quiet for a long time");
		}
		// building: when the beds are full
		if (s.freeBeds() <= 0 && s.foodDays() > 10) {
			move(g, Governance.Policy.BUILDING, 75, out, "the village is full");
		} else if (s.freeBeds() > 4) {
			move(g, Governance.Policy.BUILDING, 35, out, "there were beds to spare");
		}
		// festivals: lift a restless village if it can afford it
		if ((s.happiness() < 45 || s.legitimacy() < 35) && s.foodDays() > 15) {
			move(g, Governance.Policy.FESTIVALS, 75 + s.warmth() * 15, out, "the village needed lifting");
		} else if (s.foodDays() < 7) {
			move(g, Governance.Policy.FESTIVALS, 20, out, "there was little to feast on");
		}
		// outsiders: welcome them when beds are free and times are good, less when crowded
		if (s.freeBeds() > 2 && s.happiness() >= 55) {
			move(g, Governance.Policy.OUTSIDERS, 70 + s.warmth() * 20, out, "there is room for newcomers");
		} else if (s.freeBeds() <= 0) {
			move(g, Governance.Policy.OUTSIDERS, 35 + s.warmth() * 15, out, "the village is full");
		}
		return out;
	}

	private static void move(Governance g, Governance.Policy p, float target, List<Change> out, String why) {
		float from = g.policy(p);
		float to = Math.round(from + Math.max(-MAX_STEP, Math.min(MAX_STEP, target - from)));
		to = Math.max(0, Math.min(100, to));
		if (Math.abs(to - from) >= 1) {
			g.setPolicy(p, to);
			out.add(new Change(p, from, to, why));
		}
	}

	/** "raised the stores levy (the stores ran low)" */
	public static String describe(Change c) {
		return (c.to() > c.from() ? "raised " : "lowered ") + c.policy().displayName().toLowerCase() + " (" + c.why() + ")";
	}
}
