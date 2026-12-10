package akru.villagers.villager.goals;

import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GoalsTest {
	@Test
	void traitsShapeGoals() {
		Random r = new Random(1);
		int explore = 0;
		for (int i = 0; i < 500; i++) {
			Goals g = Goals.choose(Set.of(Trait.WANDERER), new Personality(), r);
			assertTrue(g.active().size() >= 1 && g.active().size() <= 2);
			assertEquals(g.active().size(), g.active().stream().distinct().count());
			if (g.active().contains(LifeGoal.EXPLORE)) {
				explore++;
			}
		}
		assertTrue(explore > 250, "wanderers usually want to explore: " + explore);
	}

	@Test
	void progressAndAchievement() {
		GoalProgressInputs in = new GoalProgressInputs(70, 1, true, 1, 10, 30, 60, 50, 50, 0);
		assertEquals(1f, LifeGoal.MASTER_CRAFT.progress(in));
		assertEquals(1f, LifeGoal.START_FAMILY.progress(in));
		assertEquals(0.5f, LifeGoal.GET_RICH.progress(in), 1e-6);
		Goals g = new Goals();
		g.active().add(LifeGoal.GET_RICH);
		g.active().add(LifeGoal.MASTER_CRAFT);
		assertEquals(0.75f, g.averageProgress(in), 1e-6);
		assertTrue(g.achieve(LifeGoal.MASTER_CRAFT));
		assertFalse(g.achieve(LifeGoal.MASTER_CRAFT));
		assertEquals(0.75f, g.averageProgress(in), 1e-6);
		Goals q = Goals.fromNbt(g.toNbt());
		assertEquals(g.active(), q.active());
		assertEquals(g.achieved(), q.achieved());
	}
}
