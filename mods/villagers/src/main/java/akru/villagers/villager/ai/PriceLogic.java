package akru.villagers.villager.ai;

import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.JobRank;

import java.util.Set;

/**
 * Trade price changes on top of vanilla's: good moods and friendship give discounts; bad moods,
 * dislike and greed raise prices; masters charge a little more for their skill.
 */
public final class PriceLogic {
	public static final double MAX_CHANGE = 0.3;
	/** Mood and supply together never move a price more than this. */
	public static final double MAX_TOTAL_CHANGE = 0.6;

	private PriceLogic() {
	}

	/** Fractional change, -0.3 (30% cheaper) .. +0.3. */
	public static double factor(Mood mood, float playerAffinity, Set<Trait> traits, JobRank rank) {
		double f = switch (mood) {
			case MISERABLE -> 0.2;
			case STRESSED -> 0.1;
			case UNEASY -> 0.03;
			case CONTENT -> 0;
			case HAPPY -> -0.08;
			case INSPIRED -> -0.15;
		};
		f -= 0.15 * (playerAffinity / 100.0);
		if (traits.contains(Trait.GREEDY)) {
			f += 0.1;
		}
		if (traits.contains(Trait.HONEST)) {
			f -= 0.03;
		}
		if (rank == JobRank.MASTER) {
			f += 0.05;
		}
		return Math.max(-MAX_CHANGE, Math.min(MAX_CHANGE, f));
	}

	/**
	 * Price change from the village's supply of the good in an offer.
	 *
	 * @param priceIndex    the village price index (1 normal, 3 very scarce, 0.4 glut)
	 * @param villagerSells true if the villager sells the good for emeralds; false if they buy it with emeralds
	 */
	public static double supplyFactor(double priceIndex, boolean villagerSells) {
		double f = 0.35 * (priceIndex - 1);
		f = Math.max(-0.25, Math.min(0.5, f));
		return villagerSells ? f : -f;
	}

	/** Extra items to add to (or remove from) a cost of {@code baseCount}. Never makes a price drop below 1. */
	public static int delta(int baseCount, double factor) {
		int d = (int) Math.round(baseCount * factor);
		if (baseCount + d < 1) {
			d = 1 - baseCount;
		}
		return d;
	}
}
