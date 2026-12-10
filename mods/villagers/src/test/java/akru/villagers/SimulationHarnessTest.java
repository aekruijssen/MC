package akru.villagers;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.CalendarState;
import akru.villagers.core.calendar.LifeStage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Skeleton of the headless simulation harness: runs the calendar and a synthetic population for many
 * years without Minecraft. Later phases plug needs, economy and diplomacy into this loop to tune
 * balance (do villages die out? does everyone go to war?).
 */
class SimulationHarnessTest {

	@Test
	void populationAgesThroughAllStagesOverOneLifespan() {
		int seasonLength = 30;
		CalendarState cal = new CalendarState(seasonLength);
		Random random = new Random(42);

		List<CalendarInstant> births = new ArrayList<>();
		for (int i = 0; i < 200; i++) {
			births.add(cal.now().minusSeasons(random.nextDouble() * LifeStage.LIFESPAN_SEASONS));
		}
		CalendarInstant founder = cal.now();
		births.add(founder);

		Map<LifeStage, Integer> founderStages = new EnumMap<>(LifeStage.class);
		int days = LifeStage.LIFESPAN_SEASONS * seasonLength;
		for (int d = 0; d < days; d++) {
			LifeStage.Info info = LifeStage.at(cal.now().seasonsSince(founder));
			assertFalse(info.pastLifespan());
			founderStages.merge(info.stage(), 1, Integer::sum);
			cal.advanceDays(1, seasonLength, null);
		}

		// the founder, born on day 0, spent exactly the planned number of days in each stage
		for (LifeStage s : LifeStage.values()) {
			assertEquals(s.lengthSeasons() * seasonLength, founderStages.getOrDefault(s, 0), s.name());
		}
		// the day after the last Elder day, the natural lifespan is over
		assertTrue(LifeStage.at(cal.now().seasonsSince(founder)).pastLifespan());
		assertEquals(10 + 7, cal.now().year(10)); // 7 years later

		// everyone else is now past their natural lifespan
		long survivors = births.stream().filter(b -> !LifeStage.at(cal.now().seasonsSince(b)).pastLifespan()).count();
		assertEquals(0, survivors);
	}
}
