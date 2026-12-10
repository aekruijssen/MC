package akru.villagers.villager.ai;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.GrowthLogic;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.NeedWeights;
import akru.villagers.villager.needs.Needs;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GoalDecisionTest {
	private static DecisionContext ctx(Set<Trait> traits, Personality p, boolean night, LifeGoal focus, float progress, boolean possible) {
		return new DecisionContext(new Needs(), NeedWeights.of(LifeStage.ADULT, traits, p), traits, p, LifeStage.ADULT,
				focus == null ? List.of() : List.of(focus), true, night, false, false, true, 0, true, false, true, true)
				.withFocus(focus, progress, "Practising their craft", possible);
	}

	private static DecisionMaker.Option option(DecisionContext c, Intent intent) {
		return DecisionMaker.evaluate(c).stream().filter(o -> o.intent() == intent).findFirst().orElseThrow();
	}

	@Test
	void drivenVillagersWorkOnTheirGoals() {
		Personality driven = new Personality().set(Axis.DILIGENCE, 0.8f);
		DecisionContext c = ctx(Set.of(Trait.AMBITIOUS), driven, false, LifeGoal.MASTER_CRAFT, 0.1f, true);
		assertEquals(Intent.PURSUE_GOAL, DecisionMaker.evaluate(c).get(0).intent());
		assertFalse(option(c, Intent.PURSUE_GOAL).reasons().isEmpty());
		assertTrue(option(c, Intent.PURSUE_GOAL).reasons().get(0).contains("master my craft"));
	}

	@Test
	void notWhenThereIsNothingToDoOrAtNight() {
		Personality driven = new Personality().set(Axis.DILIGENCE, 0.8f);
		double possible = option(ctx(Set.of(), driven, false, LifeGoal.MASTER_CRAFT, 0.1f, true), Intent.PURSUE_GOAL).score();
		double impossible = option(ctx(Set.of(), driven, false, LifeGoal.MASTER_CRAFT, 0.1f, false), Intent.PURSUE_GOAL).score();
		double night = option(ctx(Set.of(), driven, true, LifeGoal.MASTER_CRAFT, 0.1f, true), Intent.PURSUE_GOAL).score();
		assertTrue(impossible < possible / 2 && night < possible / 2);
		assertEquals(0, option(ctx(Set.of(), driven, false, null, 0, false), Intent.PURSUE_GOAL).score());
	}

	@Test
	void unfinishedGoalsPullHarder() {
		Personality p = new Personality();
		assertTrue(option(ctx(Set.of(), p, false, LifeGoal.EXPLORE, 0f, true), Intent.PURSUE_GOAL).score()
				> option(ctx(Set.of(), p, false, LifeGoal.EXPLORE, 0.9f, true), Intent.PURSUE_GOAL).score());
	}

	@Test
	void youngTeenagersPlayAndOldEldersStayHome() {
		Personality p = new Personality();
		DecisionContext base = ctx(Set.of(), p, false, null, 0, false);
		DecisionContext playful = base.withLifeStage(true, false);
		assertTrue(option(playful, Intent.WANDER).score() > option(base, Intent.WANDER).score());
		assertTrue(option(playful, Intent.FOLLOW_ROUTINE).score() < option(base, Intent.FOLLOW_ROUTINE).score());
		DecisionContext retired = base.withLifeStage(false, true);
		assertEquals(Intent.STAY_HOME, DecisionMaker.evaluate(retired).get(0).intent());
	}

	@Test
	void workDependsOnHowFarThroughTheStage() {
		assertFalse(GrowthLogic.canWork(new LifeStage.Info(LifeStage.CHILD, 0.9, false)));
		assertFalse(GrowthLogic.canWork(new LifeStage.Info(LifeStage.TEENAGER, 0.2, false)));
		assertTrue(GrowthLogic.isPlayful(new LifeStage.Info(LifeStage.TEENAGER, 0.2, false)));
		assertTrue(GrowthLogic.canWork(new LifeStage.Info(LifeStage.TEENAGER, 0.7, false)));
		assertTrue(GrowthLogic.canWork(new LifeStage.Info(LifeStage.ADULT, 0.5, false)));
		assertTrue(GrowthLogic.canWork(new LifeStage.Info(LifeStage.ELDER, 0.2, false)), "new Elders work part-time");
		assertFalse(GrowthLogic.canWork(new LifeStage.Info(LifeStage.ELDER, 0.8, false)));
		assertTrue(GrowthLogic.isRetired(new LifeStage.Info(LifeStage.ELDER, 0.8, false)));
		assertTrue(GrowthLogic.canPartner(LifeStage.YOUNG_ADULT));
		assertFalse(GrowthLogic.canPartner(LifeStage.TEENAGER));
		assertFalse(GrowthLogic.canPartner(LifeStage.ELDER));
	}
}
