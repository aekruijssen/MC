package akru.villagers;

import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.CalendarState;
import akru.villagers.core.calendar.Season;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CalendarTest {
	@Test
	void formatsAndParsesYearSeasonDay() {
		CalendarDate d = new CalendarDate(22, Season.SPRING, 17);
		assertEquals("22Sp17", d.format());
		assertEquals(d, CalendarDate.parse("22Sp17"));
		assertEquals(new CalendarDate(3, Season.FALL, 1), CalendarDate.parse("3fa1"));
		assertEquals("Winter 30, Year 10", new CalendarDate(10, Season.WINTER, 30).formatLong());
		assertThrows(IllegalArgumentException.class, () -> CalendarDate.parse("22Xx17"));
	}

	@Test
	void thirtyDaySeasonsFourSeasonYears() {
		CalendarState cal = new CalendarState(30);
		assertEquals("10Sp1", cal.now().toDate(10).format());
		cal.advanceDays(29, 30, null);
		assertEquals("10Sp30", cal.now().toDate(10).format());
		cal.advanceDays(1, 30, null);
		assertEquals("10Su1", cal.now().toDate(10).format());
		cal.advanceDays(90, 30, null); // Su1 -> Fa1 -> Wi1 -> next Sp1
		assertEquals("11Sp1", cal.now().toDate(10).format());
	}

	@Test
	void followsWorldDaysButNeverGoesBackwards() {
		CalendarState cal = new CalendarState(30);
		cal.syncToWorldDay(100, 30, null); // first sync just anchors
		assertEquals("10Sp1", cal.now().toDate(10).format());
		cal.syncToWorldDay(105, 30, null);
		assertEquals("10Sp6", cal.now().toDate(10).format());
		cal.syncToWorldDay(50, 30, null); // /time set backwards
		assertEquals("10Sp6", cal.now().toDate(10).format());
		cal.syncToWorldDay(52, 30, null); // and moves on from there
		assertEquals("10Sp8", cal.now().toDate(10).format());
	}

	@Test
	void alignsToExternalSeasonsOnlyForwards() {
		CalendarState cal = new CalendarState(30);
		cal.alignTo(Season.SPRING, 12, 24, null);
		assertEquals("10Sp12", cal.now().toDate(10).format());
		cal.alignTo(Season.SUMMER, 1, 24, null);
		assertEquals("10Su1", cal.now().toDate(10).format());
		cal.alignTo(Season.SPRING, 3, 24, null); // wraps to next year's spring
		assertEquals("11Sp3", cal.now().toDate(10).format());
		cal.alignTo(Season.SPRING, 1, 24, null); // same season, earlier day: keep position
		assertEquals("11Sp3", cal.now().toDate(10).format());
	}

	@Test
	void datesBeforeStartingYear() {
		CalendarInstant start = new CalendarInstant(0, 1, 30);
		CalendarInstant earlier = start.minusSeasons(5.5); // 5.5 seasons before 10Sp1
		assertEquals("8Fa16", earlier.toDate(10).format());
		assertEquals(5.5, start.seasonsSince(earlier), 1e-9);
	}

	@Test
	void ageIsCountedInSeasonsAcrossSeasonLengthChanges() {
		CalendarInstant birth = new CalendarInstant(0, 16, 30); // halfway through a 30-day season
		CalendarInstant later = new CalendarInstant(2, 13, 24); // halfway through a 24-day season
		assertEquals(2.0, later.seasonsSince(birth), 1e-9);
	}
}
