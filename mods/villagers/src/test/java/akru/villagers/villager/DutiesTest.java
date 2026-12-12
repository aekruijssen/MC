package akru.villagers.villager;

import akru.villagers.village.society.Establishment;
import org.junit.jupiter.api.Test;

import static akru.villagers.villager.Duties.Duty.*;
import static org.junit.jupiter.api.Assertions.*;

class DutiesTest {
	static Duties.Inputs who(long time, boolean child, Establishment.Kind keeps, boolean leader, boolean guard, boolean trader, boolean road,
			double roll) {
		return new Duties.Inputs(time, child, !child, keeps, leader, guard, trader, true, true, road, roll, 0.5f);
	}

	@Test
	void childrenGoToSchoolInTheMorningOnly() {
		assertEquals(SCHOOL, Duties.duty(who(2000, true, null, false, false, false, false, 0.5)));
		assertEquals(NONE, Duties.duty(who(8000, true, null, false, false, false, false, 0.5)));
		assertEquals(NONE, Duties.duty(new Duties.Inputs(2000, true, false, null, false, false, false, false, true, false, 0.5, 0.5f)), "no school, no lessons");
	}

	@Test
	void keepersKeepTheirPlacesAndTheInnkeeperWorksLate() {
		assertEquals(KEEP, Duties.duty(who(3000, false, Establishment.Kind.SCHOOL, false, false, false, false, 0.9)));
		assertEquals(NONE, Duties.duty(who(10500, false, Establishment.Kind.SCHOOL, false, false, false, false, 0.9)));
		assertEquals(KEEP, Duties.duty(who(11000, false, Establishment.Kind.TAVERN, false, false, false, false, 0.9)));
		assertEquals(KEEP, Duties.duty(who(3000, false, Establishment.Kind.SCHOOL, true, true, true, true, 0.1)), "keeping comes first");
	}

	@Test
	void theLeaderKeepsMorningOfficeHours() {
		assertEquals(OFFICE, Duties.duty(who(2000, false, null, true, false, false, false, 0.9)));
		assertEquals(NONE, Duties.duty(who(7000, false, null, true, false, false, false, 0.9)));
	}

	@Test
	void theMilitiaWatchesDayAndEvening() {
		assertEquals(WATCH, Duties.duty(who(4000, false, null, false, true, false, false, 0.2)));
		assertEquals(WATCH, Duties.duty(who(11000, false, null, false, true, false, false, 0.9)), "everyone on watch at dusk");
		assertEquals(NONE, Duties.duty(who(4000, false, null, false, true, false, false, 0.9)), "a day off now and then");
		assertEquals(NONE, Duties.duty(who(18000, false, null, false, true, false, false, 0.2)), "not at night");
	}

	@Test
	void buildersTradersAndDrinkers() {
		assertEquals(BUILD, Duties.duty(who(3000, false, null, false, false, false, true, 0.3)));
		assertEquals(NONE, Duties.duty(who(3000, false, null, false, false, false, false, 0.3)), "no road to lay");
		assertEquals(MARKET, Duties.duty(who(6000, false, null, false, false, true, false, 0.3)));
		assertEquals(NONE, Duties.duty(who(3000, false, null, false, false, true, false, 0.3)), "market's in the afternoon");
		assertEquals(TAVERN, Duties.duty(who(11000, false, null, false, false, false, false, 0.1)));
		assertEquals(NONE, Duties.duty(new Duties.Inputs(11000, false, true, null, false, false, false, true, true, false, 0.95, 0f)), "a cold one stays in");
	}

	@Test
	void waresAndRolls() {
		assertEquals("minecraft:bread", Duties.wares("minecraft:farmer"));
		assertEquals("minecraft:cod", Duties.wares("fisherman"));
		assertNull(Duties.wares("minecraft:nitwit"));
		assertNull(Duties.wares("minecraft:none"));
		double a = Duties.roll(42, 7);
		assertEquals(a, Duties.roll(42, 7), "the same all day");
		assertNotEquals(a, Duties.roll(42, 8));
		for (int i = 0; i < 100; i++) {
			double r = Duties.roll(i * 31L, i);
			assertTrue(r >= 0 && r < 1);
		}
		assertEquals("Keeping The Goose", String.format(KEEP.displayName(), "The Goose"));
	}

	@Test
	void onAFestivalDayEveryoneGathersInTheSquare() {
		Duties.Inputs farmer = new Duties.Inputs(8000, false, true, null, false, false, true, true, true, false, 0.3, 0.5f, true);
		assertEquals(FESTIVAL, Duties.duty(farmer), "the market can wait");
		assertEquals(FESTIVAL, Duties.duty(new Duties.Inputs(7000, true, false, null, false, false, false, true, true, false, 0.95, 0.5f, true)),
				"no school on a festival day");
		assertEquals(KEEP, Duties.duty(new Duties.Inputs(9000, false, true, akru.villagers.village.society.Establishment.Kind.TAVERN, false, false, false,
				true, true, false, 0.3, 0.5f, true)), "the tavern keeper is never busier");
		assertEquals(WATCH, Duties.duty(new Duties.Inputs(9000, false, true, null, false, true, false, true, true, false, 0.1, 0.5f, true)),
				"someone still keeps watch");
		assertNotEquals(FESTIVAL, Duties.duty(new Duties.Inputs(3000, false, true, null, false, false, false, true, true, false, 0.3, 0.5f, true)),
				"the morning's work first");
		assertNotEquals(FESTIVAL, Duties.duty(new Duties.Inputs(8000, false, true, null, false, false, false, true, true, false, 0.3, 0.5f, false)),
				"not on an ordinary day");
	}

	@Test
	void producersTakeTheirHarvestToTheStoresAndSomeoneFetchesWater() {
		assertEquals(DELIVER, Duties.duty(new Duties.Inputs(7500, false, true, null, false, false, true, true, true, false, 0.3, 0.5f, false, true, false)));
		assertNotEquals(DELIVER, Duties.duty(new Duties.Inputs(3000, false, true, null, false, false, true, true, true, false, 0.3, 0.5f, false, true, false)),
				"after the day's work, not before");
		assertEquals(WATER, Duties.duty(new Duties.Inputs(1000, false, true, null, false, false, false, true, true, false, 0.3, 0.5f, false, false, true)));
		assertEquals(SCHOOL, Duties.duty(new Duties.Inputs(1500, true, false, null, false, false, false, true, true, false, 0.3, 0.5f, false, false, true)),
				"children go to school, not the well");
		assertEquals(FESTIVAL, Duties.duty(new Duties.Inputs(7500, false, true, null, false, false, true, true, true, false, 0.3, 0.5f, true, true, false)),
				"the harvest waits on a festival day");
	}

	/** A person by age: child, teen, adult or elder; with or without a place of their trade; a school and a square standing. */
	private static Duties.Duty day(long time, String age, boolean workshop, double roll) {
		boolean child = age.equals("child") || age.equals("teen");
		return Duties.duty(new Duties.Inputs(time, child, age.equals("adult"), null, false, false, false, true, true, false, roll, 0.5f,
				false, false, false, false, age.equals("teen"), age.equals("elder"), workshop, true));
	}

	@Test
	void everyoneWithATradeWorksAtItsPlace() {
		assertEquals(Duties.Duty.WORK, day(3000, "adult", true, 0.5));
		assertEquals(Duties.Duty.NONE, day(3000, "adult", false, 0.5), "with no place of their trade, they go about their day");
		assertEquals(Duties.Duty.NONE, day(11000, "adult", true, 0.5), "not after hours");
	}

	@Test
	void teenagersHaveLessonsThenLearnATrade() {
		assertEquals(Duties.Duty.SCHOOL, day(2000, "teen", true, 0.5));
		assertEquals(Duties.Duty.APPRENTICE, day(5000, "teen", true, 0.5));
		assertEquals(Duties.Duty.NONE, day(5000, "teen", false, 0.5), "with no trade to learn, an afternoon off");
		assertEquals(Duties.Duty.SCHOOL, day(5000, "child", true, 0.5), "little ones stay at school");
	}

	@Test
	void childrenPlayAfterSchool() {
		assertEquals(Duties.Duty.PLAY, day(8000, "child", false, 0.5));
		assertEquals(Duties.Duty.NONE, day(8000, "child", false, 0.9), "not every child, every day");
	}

	@Test
	void theOldTeachSitOutAndTellTales() {
		assertEquals(Duties.Duty.TEACH, day(2000, "elder", false, 0.1));
		assertEquals(Duties.Duty.REST, day(7000, "elder", false, 0.5));
		assertEquals(Duties.Duty.TAVERN, day(10500, "elder", false, 0.3));
		assertEquals(Duties.Duty.NONE, day(7000, "elder", false, 0.9));
	}

	@Test
	void tradesHavePlacesToWork() {
		assertEquals(akru.villagers.village.build.BuildingKind.HEALER, Duties.workplaces("minecraft:cleric").get(0));
		assertEquals(akru.villagers.village.build.BuildingKind.PORT, Duties.workplaces("minecraft:fisherman").get(0));
		assertTrue(Duties.workplaces("minecraft:nitwit").isEmpty());
		assertTrue(Duties.workplaces(null).isEmpty());
	}
}
