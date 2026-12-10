package akru.villagers.villager.ai;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.needs.NeedWeights;
import akru.villagers.villager.needs.Needs;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DecisionMakerTest {
	private static DecisionContext ctx(Needs needs, Set<Trait> traits, Personality p, boolean hasFood, boolean night,
			boolean raining, int hostiles, boolean company, List<LifeGoal> goals) {
		return new DecisionContext(needs, NeedWeights.of(LifeStage.ADULT, traits, p), traits, p, LifeStage.ADULT, goals,
				hasFood, night, raining, false, !raining, hostiles, true, false, true, company);
	}

	private static Intent pick(DecisionContext c) {
		return DecisionMaker.evaluate(c).get(0).intent();
	}

	@Test
	void contentVillagerFollowsRoutine() {
		assertEquals(Intent.FOLLOW_ROUTINE, pick(ctx(new Needs(), Set.of(), new Personality(), true, false, false, 0, true, List.of())));
	}

	@Test
	void hungryVillagerWithFoodEats() {
		Needs n = new Needs();
		n.set(Need.HUNGER, 10);
		assertEquals(Intent.EAT, pick(ctx(n, Set.of(), new Personality(), true, false, false, 0, true, List.of())));
		assertNotEquals(Intent.EAT, pick(ctx(n, Set.of(), new Personality(), false, false, false, 0, true, List.of())));
	}

	@Test
	void cowardsFleeWhereTheBraveStay() {
		Needs n = new Needs();
		n.set(Need.SECURITY, 35);
		assertEquals(Intent.SEEK_SAFETY, pick(ctx(n, Set.of(Trait.COWARD), new Personality().set(Axis.BOLDNESS, -0.5f), true, false, false, 2, true, List.of())));
		assertNotEquals(Intent.SEEK_SAFETY, pick(ctx(n, Set.of(Trait.BRAVE), new Personality().set(Axis.BOLDNESS, 0.8f), true, false, false, 2, true, List.of())));
	}

	@Test
	void personalityChangesBehaviour() {
		Personality curious = new Personality().set(Axis.CURIOSITY, 0.9f);
		assertEquals(Intent.WANDER, pick(ctx(new Needs(), Set.of(Trait.WANDERER), curious, true, false, false, 0, true, List.of(LifeGoal.EXPLORE))));
		assertEquals(Intent.STAY_HOME, pick(ctx(new Needs(), Set.of(Trait.HOMEBODY), new Personality().set(Axis.BOLDNESS, -0.6f), true, false, true, 0, true, List.of())));
		Needs lonely = new Needs();
		lonely.set(Need.BELONGING, 15);
		assertEquals(Intent.SOCIALIZE, pick(ctx(lonely, Set.of(Trait.GOSSIP), new Personality().set(Axis.WARMTH, 0.7f), true, false, false, 0, true, List.of())));
	}

	@Test
	void tiredAtNightGoesHomeUnlessNightOwl() {
		Needs tired = new Needs();
		tired.set(Need.REST, 30);
		assertEquals(Intent.REST, pick(ctx(tired, Set.of(), new Personality(), true, true, false, 0, true, List.of())));
		Needs bitTired = new Needs();
		bitTired.set(Need.REST, 60);
		assertNotEquals(Intent.REST, pick(ctx(bitTired, Set.of(Trait.NIGHT_OWL), new Personality(), true, true, false, 0, true, List.of())));
	}

	@Test
	void everyOptionExplainsItself() {
		for (DecisionMaker.Option o : DecisionMaker.evaluate(ctx(new Needs(), Set.of(), new Personality(), true, false, false, 0, true, List.of()))) {
			assertFalse(o.reasons().isEmpty(), o.intent() + " has no reasons");
		}
	}

	@Test
	void keepsCurrentIntentUnlessClearlyBeaten() {
		List<DecisionMaker.Option> opts = List.of(
				new DecisionMaker.Option(Intent.WANDER, 0.40, List.of("x")),
				new DecisionMaker.Option(Intent.FOLLOW_ROUTINE, 0.35, List.of("y")));
		assertEquals(Intent.FOLLOW_ROUTINE, DecisionMaker.choose(opts, Intent.FOLLOW_ROUTINE).intent());
		List<DecisionMaker.Option> clear = List.of(
				new DecisionMaker.Option(Intent.EAT, 0.9, List.of("x")),
				new DecisionMaker.Option(Intent.FOLLOW_ROUTINE, 0.35, List.of("y")));
		assertEquals(Intent.EAT, DecisionMaker.choose(clear, Intent.FOLLOW_ROUTINE).intent());
	}
}
