package akru.villagers.villager.needs;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NeedsTest {
	private static final Set<Trait> NONE = Set.of();

	@Test
	void hungerFallsOverTime() {
		Needs n = new Needs();
		NeedsUpdate.apply(n, NeedInputs.calm(LifeStage.ADULT), NONE, 10);
		assertEquals(Needs.START - 35, n.get(Need.HUNGER), 0.01);
	}

	@Test
	void sleepRestoresRest() {
		Needs n = new Needs();
		n.set(Need.REST, 20);
		NeedsUpdate.apply(n, NeedInputs.calm(LifeStage.ADULT).withSleeping(true), NONE, 5);
		assertEquals(80, n.get(Need.REST), 0.01);
	}

	@Test
	void nightOwlsTireSlower() {
		Needs a = new Needs();
		Needs b = new Needs();
		NeedsUpdate.apply(a, NeedInputs.calm(LifeStage.ADULT), NONE, 10);
		NeedsUpdate.apply(b, NeedInputs.calm(LifeStage.ADULT), Set.of(Trait.NIGHT_OWL), 10);
		assertTrue(b.get(Need.REST) > a.get(Need.REST));
	}

	@Test
	void coldRainWithoutShelterHurtsWarmth() {
		Needs n = new Needs();
		NeedsUpdate.apply(n, NeedInputs.calm(LifeStage.ADULT).withShelter(false, true, 1f), NONE, 24);
		assertTrue(n.get(Need.WARMTH) < 10, "warmth " + n.get(Need.WARMTH));
		NeedsUpdate.apply(n, NeedInputs.calm(LifeStage.ADULT).withShelter(true, true, 1f), NONE, 24);
		assertTrue(n.get(Need.WARMTH) > 60, "recovers indoors");
	}

	@Test
	void dangerLowersSecurityMoreForCowards() {
		NeedInputs danger = NeedInputs.calm(LifeStage.ADULT).withDanger(3, true, false);
		Needs brave = new Needs();
		Needs coward = new Needs();
		NeedsUpdate.apply(brave, danger, Set.of(Trait.BRAVE), 3);
		NeedsUpdate.apply(coward, danger, Set.of(Trait.COWARD), 3);
		assertTrue(coward.get(Need.SECURITY) < brave.get(Need.SECURITY));
		assertTrue(coward.get(Need.SECURITY) < 40);
	}

	@Test
	void friendsAndFamilyGiveBelonging() {
		Needs lonely = new Needs();
		Needs social = new Needs();
		NeedsUpdate.apply(lonely, NeedInputs.calm(LifeStage.ADULT).withSocial(0, 0), NONE, 20);
		NeedsUpdate.apply(social, NeedInputs.calm(LifeStage.ADULT).withSocial(3, 2), NONE, 20);
		assertTrue(lonely.get(Need.BELONGING) < 40);
		assertTrue(social.get(Need.BELONGING) > 80);
	}

	@Test
	void workAndRankGiveRespectAndFulfilment() {
		Needs jobless = new Needs();
		Needs master = new Needs();
		NeedsUpdate.apply(jobless, NeedInputs.calm(LifeStage.ADULT).withWork(false, false, 0, 0), NONE, 40);
		NeedsUpdate.apply(master, NeedInputs.calm(LifeStage.ADULT).withWork(true, true, 2, 5), NONE, 40);
		assertTrue(master.get(Need.RESPECT) > jobless.get(Need.RESPECT) + 30);
		assertTrue(master.get(Need.FULFILMENT) > jobless.get(Need.FULFILMENT) + 20);
	}

	@Test
	void childrenDontNeedJobs() {
		Needs child = new Needs();
		NeedsUpdate.apply(child, NeedInputs.calm(LifeStage.CHILD).withWork(false, false, 0, 0), NONE, 40);
		assertEquals(70, child.get(Need.RESPECT), 0.5);
		float[] w = NeedWeights.of(LifeStage.CHILD, NONE, new Personality());
		assertEquals(0, w[Need.RESPECT.ordinal()]);
		assertEquals(0, w[Need.FULFILMENT.ordinal()]);
	}

	@Test
	void comfortFollowsHomeAndDiet() {
		Needs poor = new Needs();
		Needs cosy = new Needs();
		NeedsUpdate.apply(poor, NeedInputs.calm(LifeStage.ADULT).withComfort(0, 0), NONE, 50);
		NeedsUpdate.apply(cosy, NeedInputs.calm(LifeStage.ADULT).withComfort(100, 1), NONE, 50);
		assertTrue(cosy.get(Need.COMFORT) > 90);
		assertTrue(poor.get(Need.COMFORT) < 30);
	}

	@Test
	void traitsChangeWhatMatters() {
		Personality p = new Personality();
		float[] base = NeedWeights.of(LifeStage.ADULT, NONE, p);
		float[] ambitious = NeedWeights.of(LifeStage.ADULT, Set.of(Trait.AMBITIOUS), p);
		float[] homebody = NeedWeights.of(LifeStage.ADULT, Set.of(Trait.HOMEBODY), p);
		assertTrue(ambitious[Need.RESPECT.ordinal()] > base[Need.RESPECT.ordinal()]);
		assertTrue(homebody[Need.COMFORT.ordinal()] > base[Need.COMFORT.ordinal()]);
		float[] diligent = NeedWeights.of(LifeStage.ADULT, NONE, new Personality().set(Axis.DILIGENCE, 1f));
		assertTrue(diligent[Need.FULFILMENT.ordinal()] > base[Need.FULFILMENT.ordinal()]);
	}

	@Test
	void valuesStayInRangeAndRoundTrip() {
		Needs n = new Needs();
		n.add(Need.HUNGER, 500);
		n.add(Need.REST, -500);
		assertEquals(100, n.get(Need.HUNGER));
		assertEquals(0, n.get(Need.REST));
		Needs q = Needs.fromNbt(n.toNbt());
		for (Need need : Need.values()) {
			assertEquals(n.get(need), q.get(need));
		}
	}
}
