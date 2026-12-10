package akru.villagers.villager.needs;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MoodTest {
	private static final float[] W = NeedWeights.of(LifeStage.ADULT, Set.of(), new Personality());

	private static Needs all(float v) {
		Needs n = new Needs();
		for (Need need : Need.values()) {
			n.set(need, v);
		}
		return n;
	}

	@Test
	void moodFollowsNeeds() {
		assertEquals(Mood.INSPIRED, MoodCalculator.calculate(all(95), W, 0, new Personality()).mood());
		assertEquals(Mood.CONTENT, MoodCalculator.calculate(all(62), W, 0, new Personality()).mood());
		assertEquals(Mood.MISERABLE, MoodCalculator.calculate(all(5), W, 0, new Personality()).mood());
	}

	@Test
	void oneDesperateNeedDragsMoodDownAndIsExplained() {
		Needs n = all(70);
		n.set(Need.HUNGER, 2);
		MoodCalculator.Result r = MoodCalculator.calculate(n, W, 0, new Personality());
		assertTrue(r.score() < 50, "score " + r.score());
		assertTrue(r.reasons().get(0).contains("hunger"), r.reasons().toString());
	}

	@Test
	void memoriesShiftMood() {
		float neutral = MoodCalculator.calculate(all(60), W, 0, new Personality()).score();
		float sad = MoodCalculator.calculate(all(60), W, -25, new Personality()).score();
		assertTrue(sad < neutral - 20);
	}

	@Test
	void volatileVillagersSwingFurther() {
		float calm = MoodCalculator.calculate(all(90), W, 0, new Personality().set(Axis.TEMPER, 1f)).score();
		float volatile_ = MoodCalculator.calculate(all(90), W, 0, new Personality().set(Axis.TEMPER, -1f)).score();
		assertTrue(volatile_ > calm);
	}

	@Test
	void thresholds() {
		assertEquals(Mood.MISERABLE, Mood.ofScore(0));
		assertEquals(Mood.STRESSED, Mood.ofScore(25));
		assertEquals(Mood.HAPPY, Mood.ofScore(80));
		assertEquals(Mood.INSPIRED, Mood.ofScore(100));
	}
}
