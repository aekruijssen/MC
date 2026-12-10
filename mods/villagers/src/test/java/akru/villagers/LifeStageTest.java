package akru.villagers;

import akru.villagers.core.calendar.LifeStage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LifeStageTest {
	@Test
	void stageLengthsMatchThePlan() {
		assertEquals(1, LifeStage.BABY.lengthSeasons());
		assertEquals(3, LifeStage.CHILD.lengthSeasons());
		assertEquals(4, LifeStage.TEENAGER.lengthSeasons());
		assertEquals(8, LifeStage.YOUNG_ADULT.lengthSeasons());
		assertEquals(8, LifeStage.ADULT.lengthSeasons());
		assertEquals(4, LifeStage.ELDER.lengthSeasons());
		int total = 0;
		for (LifeStage s : LifeStage.values()) {
			total += s.lengthSeasons();
		}
		assertEquals(LifeStage.LIFESPAN_SEASONS, total);
		assertEquals(28, total); // 7 years
	}

	@Test
	void stageAndProgress() {
		assertEquals(LifeStage.BABY, LifeStage.at(0).stage());
		assertEquals(LifeStage.BABY, LifeStage.at(0.99).stage());
		assertEquals(LifeStage.CHILD, LifeStage.at(1).stage());
		assertEquals(LifeStage.TEENAGER, LifeStage.at(4).stage());
		assertEquals(LifeStage.YOUNG_ADULT, LifeStage.at(8).stage());
		assertEquals(LifeStage.ADULT, LifeStage.at(16).stage());
		assertEquals(LifeStage.ELDER, LifeStage.at(24).stage());

		LifeStage.Info midTeen = LifeStage.at(6);
		assertEquals(LifeStage.TEENAGER, midTeen.stage());
		assertEquals(50, midTeen.progressPercent());
		assertFalse(midTeen.pastLifespan());

		LifeStage.Info gone = LifeStage.at(28);
		assertTrue(gone.pastLifespan());
		assertEquals(LifeStage.ELDER, gone.stage());
	}
}
