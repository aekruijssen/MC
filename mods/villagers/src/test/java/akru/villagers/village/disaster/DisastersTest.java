package akru.villagers.village.disaster;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.economy.Hardship;
import akru.villagers.village.environment.Hazard;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisastersTest {

	private static Disasters.Odds odds(Set<Hazard> h, Season s) {
		return new Disasters.Odds(h, s, 30, 0, 0, 1);
	}

	@Test
	void theLandDecidesWhatCanHappen() {
		Set<Hazard> plain = Set.of(Hazard.NIGHT_RAIDERS);
		assertEquals(0, Disasters.chance(Disaster.Kind.FLOOD, odds(plain, Season.SPRING)), "no river, no flood");
		assertTrue(Disasters.chance(Disaster.Kind.FLOOD, odds(Set.of(Hazard.FLOOD), Season.SPRING)) > 0);
		assertTrue(Disasters.chance(Disaster.Kind.FIRE, odds(plain, Season.SUMMER)) > 0, "fire anywhere");
		assertTrue(Disasters.chance(Disaster.Kind.SICKNESS, odds(plain, Season.WINTER)) > 0, "sickness anywhere");
		assertEquals(0, Disasters.chance(Disaster.Kind.HARSH_WINTER, odds(Set.of(Hazard.HARSH_WINTER), Season.SUMMER)), "no harsh winter in summer");
		assertEquals(0, Disasters.chance(Disaster.Kind.DROUGHT, odds(Set.of(Hazard.DROUGHT), Season.WINTER)));
		assertEquals(2 * Disasters.chance(Disaster.Kind.FIRE, odds(plain, Season.SUMMER)),
				Disasters.chance(Disaster.Kind.FIRE, odds(Set.of(Hazard.WILDFIRE), Season.SUMMER)), 1e-12, "dry woods burn twice as often");
	}

	@Test
	void crowdingAndHungerBreedSickness() {
		double calm = Disasters.chance(Disaster.Kind.SICKNESS, new Disasters.Odds(Set.of(), Season.FALL, 30, 0, 0, 1));
		double bad = Disasters.chance(Disaster.Kind.SICKNESS, new Disasters.Odds(Set.of(), Season.FALL, 30, 1, 1, 1));
		assertEquals(4 * calm, bad, 1e-12);
		double off = Disasters.chance(Disaster.Kind.SICKNESS, new Disasters.Odds(Set.of(), Season.FALL, 30, 0, 0, 0));
		assertEquals(0, off, "rate 0 turns them off");
	}

	@Test
	void aRiverVillageFloodsAboutAsOftenAsDesigned() {
		Random r = new Random(5);
		Set<Hazard> river = Set.of(Hazard.FLOOD);
		int floods = 0;
		int years = 200;
		for (int day = 0; day < years * 120; day++) {
			Season s = Season.values()[(day / 30) % 4];
			if (r.nextDouble() < Disasters.chance(Disaster.Kind.FLOOD, odds(river, s))) {
				floods++;
			}
		}
		double perYear = floods / (double) years;
		assertTrue(perYear > 0.2 && perYear < 0.42, "about " + Disaster.Kind.FLOOD.perYear + " a year: " + perYear);
	}

	@Test
	void oneAtATimeOfEachKindAndNoMoreThanTwo() {
		Disasters.Odds certain = new Disasters.Odds(Set.of(Hazard.values()), Season.FALL, 30, 1, 1, 1e9);
		List<Disaster> active = new ArrayList<>();
		Disaster first = Disasters.roll(active, certain, 10, "1Fa10", new Random(1));
		assertTrue(first != null);
		active.add(first);
		Disaster second = Disasters.roll(active, certain, 10, "1Fa10", new Random(1));
		assertTrue(second != null && second.kind != first.kind);
		active.add(second);
		assertNull(Disasters.roll(active, certain, 10, "1Fa10", new Random(1)), "two is enough for any village");
		for (int seed = 0; seed < 50; seed++) {
			Disaster d = Disasters.start(Disaster.Kind.DROUGHT, 0, "x", new Random(seed));
			assertTrue(d.days >= 15 && d.days <= 30 && d.severity >= 0.3f && d.severity <= 1f);
		}
		Disaster d = new Disaster(Disaster.Kind.FLOOD, "x", 10, 4, 0.5f);
		assertTrue(!d.over(13) && d.over(14));
		assertEquals(2, d.daysLeft(12));
	}

	@Test
	void whatEachTakes() {
		Economy e = stocked();
		Disasters.Strike fire = Disasters.strike(new Disaster(Disaster.Kind.FIRE, "x", 0, 1, 1f), e);
		assertEquals(40, fire.lost().get(Good.WOOD), 1e-6, "a terrible fire burns 40% of the wood");
		assertEquals(60, e.stock(Good.WOOD), 1e-6);
		assertTrue(!fire.lost().containsKey(Good.FISH), "not the fish");
		assertTrue(fire.security() < 0 && fire.comfort() < 0);
		Economy f = stocked();
		Disasters.Strike flood = Disasters.strike(new Disaster(Disaster.Kind.FLOOD, "x", 0, 3, 0.3f), f);
		assertTrue(flood.lost().get(Good.GRAIN) > 20 && !flood.lost().containsKey(Good.WOOD), "a flood spoils grain, not wood");
		assertTrue(Disasters.strike(new Disaster(Disaster.Kind.DROUGHT, "x", 0, 20, 1f), stocked()).lost().isEmpty(), "a drought takes nothing at once");
	}

	@Test
	void hardTimesWeighOnTheDays() {
		assertEquals(Hardship.NONE.yield(Good.GRAIN), Disasters.hardship(List.of()).yield(Good.GRAIN));
		Hardship drought = Disasters.hardship(List.of(new Disaster(Disaster.Kind.DROUGHT, "x", 0, 20, 1f)));
		assertEquals(0.4, drought.yield(Good.GRAIN), 1e-9);
		assertEquals(1, drought.yield(Good.FISH), 1e-9);
		Hardship both = Disasters.hardship(List.of(new Disaster(Disaster.Kind.DROUGHT, "x", 0, 20, 1f), new Disaster(Disaster.Kind.FLOOD, "x", 0, 3, 1f)));
		assertEquals(0.4 * 0.7, both.yield(Good.GRAIN), 1e-9, "they compound");
		assertEquals(0.5, Disasters.hardship(List.of(new Disaster(Disaster.Kind.HARSH_WINTER, "x", 0, 20, 1f))).cold(), 1e-9);
		assertEquals(0.2, Disasters.hardship(List.of(new Disaster(Disaster.Kind.SICKNESS, "x", 0, 9, 0.5f))).sick(), 1e-6);
		assertEquals(0.2, Disasters.hardship(List.of(new Disaster(Disaster.Kind.STORM, "x", 0, 3, 1f))).yield(Good.FISH), 1e-6);
	}

	@Test
	void friendsSendWhatTheyCanSpare() {
		Disaster flood = new Disaster(Disaster.Kind.FLOOD, "x", 0, 3, 0.6f);
		Economy giver = stocked();
		giver.demand.put(Good.GRAIN, 2.0);
		Economy needy = new Economy();
		assertTrue(Disasters.aid(giver, needy, flood, 10).isEmpty(), "not from those who don't care");
		List<Disasters.Aid> sent = Disasters.aid(giver, needy, flood, 50);
		Disasters.Aid grain = sent.stream().filter(a -> a.good() == Good.GRAIN).findFirst().orElseThrow();
		assertEquals(needy.stock(Good.GRAIN), grain.amount(), 1e-9, "it arrives");
		assertEquals(100 - grain.amount(), giver.stock(Good.GRAIN), 1e-9, "and leaves");
		assertTrue(giver.stock(Good.GRAIN) >= 2 * Disasters.AID_KEEP_DAYS, "they keep enough for themselves");
		assertTrue(sent.stream().noneMatch(a -> a.good() == Good.WOOD), "food after a flood, not wood");
		Economy fond = stocked();
		fond.demand.put(Good.GRAIN, 2.0);
		double more = Disasters.aid(fond, new Economy(), flood, 95).stream().filter(a -> a.good() == Good.GRAIN).findFirst().orElseThrow().amount();
		assertTrue(more > grain.amount(), "close friends give more");
		Economy poor = new Economy();
		poor.add(Good.GRAIN, 10);
		poor.demand.put(Good.GRAIN, 2.0);
		assertTrue(Disasters.aid(poor, new Economy(), flood, 90).isEmpty(), "nothing to spare, nothing sent");
	}

	private static Economy stocked() {
		Economy e = new Economy();
		Map<Good, Double> m = new EnumMap<>(Good.class);
		for (Good g : List.of(Good.WOOD, Good.GRAIN, Good.PRODUCE, Good.FISH, Good.TOOLS)) {
			m.put(g, 100.0);
		}
		m.forEach(e::add);
		return e;
	}

	@Test
	void lawsHelp() {
		var lantern = new akru.villagers.village.society.Governance.Law();
		lantern.name = "The Lantern Law";
		var healers = new akru.villagers.village.society.Governance.Law();
		healers.name = "Healer's Due";
		var laws = akru.villagers.village.society.Laws.of(List.of(lantern, healers));
		double plain = Disasters.chance(Disaster.Kind.FIRE, odds(Set.of(), Season.SUMMER));
		double careful = Disasters.chance(Disaster.Kind.FIRE, new Disasters.Odds(Set.of(), Season.SUMMER, 30, 0, 0, 1, laws));
		assertEquals(plain * akru.villagers.village.society.Laws.FIRE_CARE, careful, 1e-12, "the lantern law means fewer fires");
		List<Disaster> sick = List.of(new Disaster(Disaster.Kind.SICKNESS, "x", 0, 9, 1f));
		assertTrue(Disasters.hardship(sick, laws).sick() < Disasters.hardship(sick).sick(), "healers ease sickness");
	}
}
