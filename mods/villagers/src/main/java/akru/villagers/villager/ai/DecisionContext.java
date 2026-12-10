package akru.villagers.villager.ai;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.Needs;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;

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
		boolean companyAvailable) {
}
