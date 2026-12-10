package akru.villagers.villager.ai;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.Needs;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/** Everything the decision maker considers. Built from the world each update. */
public record DecisionContext(
		Needs needs,
		float[] needWeights,
		Set<Trait> traits,
		Personality personality,
		LifeStage stage,
		List<LifeGoal> goals,
		boolean hasFood,
		boolean night,
		boolean raining,
		boolean cold,
		boolean sheltered,
		int hostilesNearby,
		boolean hasHome,
		boolean atHome,
		boolean employed,
		boolean companyAvailable,
		/** The life goal they'd work on now, or null. */
		@Nullable LifeGoal focusGoal,
		float focusProgress,
		/** What they'd do for it, e.g. "Courting". */
		String focusAction,
		/** Whether there's anything to do for it right here (someone to court, a job site...). */
		boolean focusPossible,
		/** Early Teenager: still plays more than works. */
		boolean playful,
		/** Late Elder: retired. */
		boolean retired) {

	/** A context without goal or life-stage details (for tests and simple callers). */
	public DecisionContext(Needs needs, float[] needWeights, Set<Trait> traits, Personality personality, LifeStage stage,
			List<LifeGoal> goals, boolean hasFood, boolean night, boolean raining, boolean cold, boolean sheltered,
			int hostilesNearby, boolean hasHome, boolean atHome, boolean employed, boolean companyAvailable) {
		this(needs, needWeights, traits, personality, stage, goals, hasFood, night, raining, cold, sheltered, hostilesNearby,
				hasHome, atHome, employed, companyAvailable, null, 0f, "", false, false, false);
	}

	public DecisionContext withFocus(@Nullable LifeGoal goal, float progress, String action, boolean possible) {
		return new DecisionContext(needs, needWeights, traits, personality, stage, goals, hasFood, night, raining, cold, sheltered,
				hostilesNearby, hasHome, atHome, employed, companyAvailable, goal, progress, action, possible, playful, retired);
	}

	public DecisionContext withLifeStage(boolean playful, boolean retired) {
		return new DecisionContext(needs, needWeights, traits, personality, stage, goals, hasFood, night, raining, cold, sheltered,
				hostilesNearby, hasHome, atHome, employed, companyAvailable, focusGoal, focusProgress, focusAction, focusPossible, playful, retired);
	}
}
