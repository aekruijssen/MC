package akru.villagers.villager;

import akru.villagers.core.calendar.LifeStage;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class InitialAgeTest {
	@Test
	void vanillaBabiesAreBabiesOrChildren() {
		Random r = new Random(1);
		for (int i = 0; i < 2000; i++) {
			LifeStage s = LifeStage.at(InitialAge.seasonsLived(true, r)).stage();
			assertTrue(s == LifeStage.BABY || s == LifeStage.CHILD, s.name());
		}
	}

	@Test
	void adultsAreSpreadOverAdultStages() {
		Random r = new Random(2);
		Map<LifeStage, Integer> counts = new EnumMap<>(LifeStage.class);
		int n = 10_000;
		for (int i = 0; i < n; i++) {
			LifeStage.Info info = LifeStage.at(InitialAge.seasonsLived(false, r));
			assertTrue(info.stage().isAdult());
			assertFalse(info.pastLifespan());
			assertTrue(info.progress() < InitialAge.MAX_PROGRESS + 1e-9, "never recorded at the very end of a stage");
			counts.merge(info.stage(), 1, Integer::sum);
		}
		// leaning young, so a village found in the world has years in it yet
		assertEquals(0.45, counts.get(LifeStage.YOUNG_ADULT) / (double) n, 0.03);
		assertEquals(0.42, counts.get(LifeStage.ADULT) / (double) n, 0.03);
		assertEquals(0.13, counts.get(LifeStage.ELDER) / (double) n, 0.03);
	}

	@Test
	void sameSeedSameAge() {
		assertEquals(InitialAge.seasonsLived(false, new Random(7)), InitialAge.seasonsLived(false, new Random(7)));
	}
}
