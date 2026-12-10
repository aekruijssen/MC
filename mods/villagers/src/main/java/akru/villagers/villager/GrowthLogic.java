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

	/** Can take a job (vanilla job sites). Teenagers start as apprentices. */
	public static boolean canWork(LifeStage stage) {
		return stage.ordinal() >= LifeStage.TEENAGER.ordinal();
	}
}
