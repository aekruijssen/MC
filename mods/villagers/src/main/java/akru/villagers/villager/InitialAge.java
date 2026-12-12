package akru.villagers.villager;

import akru.villagers.core.calendar.LifeStage;

import java.util.Random;

/**
 * Estimated age for villagers that already existed before we started tracking them.
 * Vanilla babies become Babies or Children; adults are spread over Young adult, Adult and Elder.
 */
public final class InitialAge {
	/** Share of vanilla babies recorded as Baby (the rest are Child). */
	static final float BABY_SHARE = 0.4f;
	/** Cumulative shares for adults: Young adult below the first, Adult below the second, else Elder. */
	static final float YOUNG_ADULT_SHARE = 0.45f;
	static final float ADULT_SHARE_CUMULATIVE = 0.87f;
	/** Never start someone in the last 5% of a stage, so nobody changes stage the moment they're recorded. */
	static final double MAX_PROGRESS = 0.95;

	private InitialAge() {
	}

	public static LifeStage pickStage(boolean vanillaBaby, Random random) {
		if (vanillaBaby) {
			return random.nextFloat() < BABY_SHARE ? LifeStage.BABY : LifeStage.CHILD;
		}
		float r = random.nextFloat();
		return r < YOUNG_ADULT_SHARE ? LifeStage.YOUNG_ADULT : r < ADULT_SHARE_CUMULATIVE ? LifeStage.ADULT : LifeStage.ELDER;
	}

	/** Seasons already lived. */
	public static double seasonsLived(boolean vanillaBaby, Random random) {
		LifeStage stage = pickStage(vanillaBaby, random);
		return stage.startSeasons() + random.nextDouble() * stage.lengthSeasons() * MAX_PROGRESS;
	}
}
