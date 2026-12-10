package akru.villagers.villager;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.needs.Mood;

/** Life-stage rules applied to vanilla villagers. */
public final class GrowthLogic {
	/** Vanilla "baby" age we hold young villagers at. Vanilla counts up toward 0, so we keep resetting it. */
	public static final int HOLD_BABY_AGE = -24000;

	private GrowthLogic() {
	}

	/** Babies and Children use the vanilla baby (small) villager; Teenagers and up are full size. */
	public static boolean shouldBeVanillaBaby(LifeStage stage) {
		return stage == LifeStage.BABY || stage == LifeStage.CHILD;
	}

	/** Only Young adults and Adults have children, and not while miserable. */
	public static boolean canHaveChildren(LifeStage stage, Mood mood) {
		return (stage == LifeStage.YOUNG_ADULT || stage == LifeStage.ADULT) && mood != Mood.MISERABLE;
	}

	/** Old enough to work at all (from Teenager). Use {@link #canWork(LifeStage.Info)} for the finer rule. */
	public static boolean canWork(LifeStage stage) {
		return stage.ordinal() >= LifeStage.TEENAGER.ordinal();
	}

	/** Point in the Teenager stage where play gives way to an apprenticeship. */
	public static final double APPRENTICESHIP_STARTS = 0.5;
	/** Point in the Elder stage where part-time work ends and they retire. */
	public static final double RETIREMENT = 0.5;

	/**
	 * Works (and learns on the job): late Teenagers as apprentices, Young adults and Adults, and
	 * Elders part-time until they retire halfway through the stage.
	 */
	public static boolean canWork(LifeStage.Info info) {
		return switch (info.stage()) {
			case BABY, CHILD -> false;
			case TEENAGER -> info.progress() >= APPRENTICESHIP_STARTS;
			case YOUNG_ADULT, ADULT -> true;
			case ELDER -> info.progress() < RETIREMENT;
		};
	}

	/** Early Teenagers still play with the children. */
	public static boolean isPlayful(LifeStage.Info info) {
		return info.stage() == LifeStage.CHILD || (info.stage() == LifeStage.TEENAGER && info.progress() < APPRENTICESHIP_STARTS);
	}

	/** Late Elders stay home and pass on what they know. */
	public static boolean isRetired(LifeStage.Info info) {
		return info.stage() == LifeStage.ELDER && info.progress() >= RETIREMENT;
	}

	/** Elders teach with the weight of a lifetime: a mentor's bonus is multiplied by this. */
	public static final float ELDER_TEACHING = 1.25f;

	/** Who can take a partner: Young adults and Adults. */
	public static boolean canPartner(LifeStage stage) {
		return stage == LifeStage.YOUNG_ADULT || stage == LifeStage.ADULT;
	}
}
