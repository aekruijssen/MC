package akru.villagers.state;

import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.skills.Specialisations;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HistoryGeneratorTest {
	static final int START_YEAR = 10;
	static final CalendarInstant TODAY = new CalendarInstant(4 * 30 + 2, 12, 30); // year 40, Fall

	static double s(String date) {
		return CalendarInstant.of(CalendarDate.parse(date), START_YEAR, 30).asSeasons();
	}

	static HistoryGenerator.Options options(double years, long seed) {
		Map<String, Skill> skills = Map.of("minecraft:farmer", Skill.FARMING, "minecraft:armorer", Skill.SMITHING,
				"minecraft:librarian", Skill.SCHOLARSHIP);
		Map<String, List<Specialisations.Option>> specs = Map.of("minecraft:farmer",
				List.of(new Specialisations.Option("Vintner", Set.of()), new Specialisations.Option("Herbalist", Set.of(Trait.GREEN_THUMB))));
		return new HistoryGenerator.Options(TODAY, years, START_YEAR, List.of("minecraft:farmer", "minecraft:armorer", "minecraft:librarian"),
				skills, specs, seed);
	}

	static HistoryGenerator.VillageInput village(int living, long seed) {
		Random r = new Random(seed);
		List<HistoryGenerator.Living> people = new ArrayList<>();
		for (int i = 0; i < living; i++) {
			double age = r.nextDouble() * 27; // any stage
			people.add(new HistoryGenerator.Living(UUID.randomUUID().toString(), TODAY.minusSeasons(age), "Given" + i, "Fam" + (i % 4),
					i % 3 == 0 ? "minecraft:farmer" : "minecraft:none"));
		}
		return new HistoryGenerator.VillageInput(7, "Oakbury", List.of("Ada", "Bram", "Cora", "Dain", "Edda", "Finn"),
				List.of("Thatcher", "Miller", "Cooper", "Fisher", "Weaver"), Map.of(), people);
	}

	static Scenario generate(int living, double years, long seed) {
		return HistoryGenerator.generate(List.of(village(living, seed)), options(years, seed));
	}

	@RepeatedTest(100)
	void familiesAreBiologicallyAndHistoricallyConsistent(org.junit.jupiter.api.RepetitionInfo info) {
		long seed = info.getCurrentRepetition() * 7919L;
		Scenario sc = generate(14, 25, seed);
		Scenario.ScenarioVillage v = sc.villages.get(0);
		Map<String, Scenario.Person> byKey = new HashMap<>();
		for (Scenario.Person p : v.people) {
			byKey.put(p.key, p);
		}
		double now = TODAY.asSeasons();
		for (Scenario.Person p : v.people) {
			double born = s(p.born);
			assertTrue(born <= now + 1e-6, p.key + " born in the future");
			if (!p.isAlive()) {
				assertNotNull(p.died, p.key + " has no end date");
				double died = s(p.died);
				assertTrue(died >= born - 1e-6 && died <= now + 1e-6, p.key + " died outside their life");
				assertTrue(died - born <= LifeStage.LIFESPAN_SEASONS + 0.05, p.key + " outlived the lifespan");
				assertNotNull(p.deathCause);
			}
			if (!p.parents.isEmpty()) {
				assertEquals(2, p.parents.size());
				for (String key : p.parents) {
					Scenario.Person parent = byKey.get(key);
					assertNotNull(parent, "parent exists");
					double age = born - s(parent.born);
					assertTrue(age >= LifeStage.YOUNG_ADULT.startSeasons() - 0.05 && age <= LifeStage.ELDER.startSeasons() + 0.05,
							"parent " + parent.key + " was " + age + " seasons old at " + p.key + "'s birth");
					if (parent.died != null) {
						assertTrue(s(parent.died) >= born - 0.05, "parent alive at the birth");
					}
				}
				assertEquals(byKey.get(p.parents.get(0)).family, p.family, "family names carry down");
			}
			if (p.partner != null) {
				Scenario.Person partner = byKey.get(p.partner);
				assertEquals(p.key, partner.partner, "partners both ways");
				assertFalse(!p.parents.isEmpty() && p.parents.stream().anyMatch(partner.parents::contains), "siblings aren't partners");
			}
		}
	}

	@Test
	void theLivingAreKeptAndGivenRichLives() {
		HistoryGenerator.VillageInput in = village(10, 3);
		Scenario sc = HistoryGenerator.generate(List.of(in), options(30, 3));
		Scenario.ScenarioVillage v = sc.villages.get(0);
		assertEquals(7, v.bindVillage);
		for (HistoryGenerator.Living l : in.living()) {
			Scenario.Person p = v.people.stream().filter(x -> l.profileId().equals(x.profile)).findFirst().orElseThrow();
			assertTrue(p.isAlive());
			assertEquals(l.given(), p.given, "living keep their given names");
			assertEquals(l.birth().toDate(START_YEAR).format(), p.born, "and their birthdays");
			assertFalse(p.knowledge.isEmpty(), "they know things");
			assertTrue(p.knowledge.stream().anyMatch(f -> f.key.startsWith("lore:founding")), "how the village began");
			assertFalse(p.past.isEmpty(), "they have a past");
			assertNotNull(p.traits);
			assertNotNull(p.personality);
		}
		assertTrue(v.people.size() > in.living().size(), "ancestors were added");
		assertTrue(v.people.stream().anyMatch(p -> "dead".equals(p.status)));
		assertFalse(v.past.isEmpty(), "the village has a chronicle");
		assertTrue(v.past.get(0).contains("founded"), "it starts with the founding");
		assertNotNull(v.founded);
		assertFalse(v.population.isEmpty(), "population over the years");
	}

	@Test
	void longerHistoriesHaveMoreGenerations() {
		int shortDepth = maxDepth(generate(12, 6, 5));
		int longDepth = maxDepth(generate(12, 40, 5));
		assertTrue(longDepth > shortDepth, shortDepth + " vs " + longDepth);
		assertTrue(longDepth >= 4, "40 years is several generations: " + longDepth);
	}

	@Test
	void sameSeedSameHistory() {
		HistoryGenerator.VillageInput in = village(8, 11);
		String a = ScenarioIO.toJson(HistoryGenerator.generate(List.of(in), options(20, 11)));
		String b = ScenarioIO.toJson(HistoryGenerator.generate(List.of(in), options(20, 11)));
		assertEquals(a, b);
	}

	@Test
	void bigVillagesStayBounded() {
		Scenario sc = generate(80, 200, 2);
		assertTrue(sc.villages.get(0).people.size() <= HistoryGenerator.MAX_PEOPLE_PER_VILLAGE + 80);
	}

	@Test
	void anEmptyVillageStillGetsAStory() {
		Scenario sc = generate(0, 10, 1);
		assertFalse(sc.villages.get(0).past.isEmpty());
	}

	@Test
	void scenarioJsonRoundTrips() {
		Scenario sc = generate(5, 10, 9);
		Scenario back = ScenarioIO.fromJson(ScenarioIO.toJson(sc));
		assertEquals(sc.villages.get(0).people.size(), back.villages.get(0).people.size());
		assertEquals(ScenarioIO.toJson(sc), ScenarioIO.toJson(back));
		assertTrue(ScenarioIO.validName("my-world_2"));
		assertFalse(ScenarioIO.validName("../escape"));
		assertFalse(ScenarioIO.validName(""));
	}

	@Test
	void handWrittenFilesNeedOnlyTheBasics() {
		Scenario sc = ScenarioIO.fromJson("""
				{"villages": [{"name": "Testholm", "people": [
				  {"key": "a", "given": "Alva", "born": "20Sp1", "status": "dead", "died": "26Sp1"},
				  {"key": "b", "given": "Bram", "born": "26Su3", "parents": ["a"]}
				]}]}""");
		assertEquals(1, sc.version);
		Scenario.Person bram = sc.villages.get(0).people.get(1);
		assertTrue(bram.isAlive());
		assertEquals(List.of("a"), bram.parents);
		assertFalse(sc.villages.get(0).people.get(0).isAlive());
	}

	private static int maxDepth(Scenario sc) {
		Map<String, Scenario.Person> byKey = new HashMap<>();
		for (Scenario.Person p : sc.villages.get(0).people) {
			byKey.put(p.key, p);
		}
		int best = 0;
		for (Scenario.Person p : sc.villages.get(0).people) {
			int d = 1;
			Scenario.Person cur = p;
			while (!cur.parents.isEmpty()) {
				cur = byKey.get(cur.parents.get(0));
				d++;
			}
			best = Math.max(best, d);
		}
		return best;
	}
}
