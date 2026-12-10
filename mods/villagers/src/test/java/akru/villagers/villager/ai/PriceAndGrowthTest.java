package akru.villagers.villager.ai;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.GrowthLogic;
import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.JobRank;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PriceAndGrowthTest {
	@Test
	void moodFriendshipAndGreedMovePrices() {
		double content = PriceLogic.factor(Mood.CONTENT, 0, Set.of(), JobRank.JOURNEYMAN);
		assertEquals(0, content, 1e-9);
		assertTrue(PriceLogic.factor(Mood.INSPIRED, 0, Set.of(), JobRank.JOURNEYMAN) < 0);
		assertTrue(PriceLogic.factor(Mood.MISERABLE, 0, Set.of(), JobRank.JOURNEYMAN) > 0);
		assertTrue(PriceLogic.factor(Mood.CONTENT, 80, Set.of(), JobRank.JOURNEYMAN) < 0, "friends get discounts");
		assertTrue(PriceLogic.factor(Mood.CONTENT, 0, Set.of(Trait.GREEDY), JobRank.JOURNEYMAN) > 0);
		double extreme = PriceLogic.factor(Mood.MISERABLE, -100, Set.of(Trait.GREEDY), JobRank.MASTER);
		assertEquals(PriceLogic.MAX_CHANGE, extreme, 1e-9);
	}

	@Test
	void priceNeverDropsBelowOne() {
		assertEquals(0, PriceLogic.delta(1, -0.3));
		assertEquals(3, PriceLogic.delta(10, 0.3));
		assertEquals(-3, PriceLogic.delta(10, -0.3));
	}

	@Test
	void growthRules() {
		assertTrue(GrowthLogic.shouldBeVanillaBaby(LifeStage.BABY));
		assertTrue(GrowthLogic.shouldBeVanillaBaby(LifeStage.CHILD));
		assertFalse(GrowthLogic.shouldBeVanillaBaby(LifeStage.TEENAGER));
		assertFalse(GrowthLogic.canHaveChildren(LifeStage.TEENAGER, Mood.HAPPY));
		assertTrue(GrowthLogic.canHaveChildren(LifeStage.YOUNG_ADULT, Mood.CONTENT));
		assertTrue(GrowthLogic.canHaveChildren(LifeStage.ADULT, Mood.STRESSED));
		assertFalse(GrowthLogic.canHaveChildren(LifeStage.ADULT, Mood.MISERABLE));
		assertFalse(GrowthLogic.canHaveChildren(LifeStage.ELDER, Mood.INSPIRED));
		assertTrue(GrowthLogic.canWork(LifeStage.TEENAGER));
		assertFalse(GrowthLogic.canWork(LifeStage.CHILD));
	}
}
