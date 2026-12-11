package akru.villagers.state;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.SocietyTemplate;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static akru.villagers.state.HistoryGeneratorTest.TODAY;
import static akru.villagers.state.HistoryGeneratorTest.s;
import static org.junit.jupiter.api.Assertions.*;

/** Generated societies must agree with the people they're made from. */
class SocietyGeneratorTest {
	static final List<String> CULTURES = List.of("plains", "desert", "savanna", "snow", "taiga", "jungle", "swamp");
	static final double ADULT = LifeStage.YOUNG_ADULT.startSeasons();

	static SocietyTemplate template(String culture) throws Exception {
		String json = Files.readString(Path.of("src/main/resources/data/villagers/villagers/cultures/" + culture + ".json"));
		return SocietyTemplate.fromCulture(JsonParser.parseString(json).getAsJsonObject());
	}

	static Scenario.ScenarioVillage generate(String culture, int living, double years, long seed) throws Exception {
		HistoryGenerator.VillageInput base = HistoryGeneratorTest.village(living, seed);
		HistoryGenerator.VillageInput in = new HistoryGenerator.VillageInput(base.id(), base.name(), base.givenNames(), base.familyNames(),
				base.traitBias(), base.living(), template(culture));
		return HistoryGenerator.generate(List.of(in), HistoryGeneratorTest.options(years, seed)).villages.get(0);
	}

	@RepeatedTest(70)
	void societiesAgreeWithThePeople(RepetitionInfo info) throws Exception {
		int n = info.getCurrentRepetition();
		String culture = CULTURES.get(n % CULTURES.size());
		Scenario.ScenarioVillage v = generate(culture, 8 + n % 14, 15 + (n * 7) % 70, n * 104729L);
		Society s = v.society;
		assertNotNull(s, "every generated village gets a society");
		Map<String, Scenario.Person> people = new HashMap<>();
		v.people.forEach(p -> people.put(p.key, p));
		double now = TODAY.asSeasons();
		String where = culture + " #" + n;

		// everyone referred to is a real person of the village
		for (Ref r : s.refs()) {
			assertNotNull(r.id, where + ": ref without id: " + r.name);
			assertTrue(people.containsKey(r.id), where + ": unknown person " + r.id + " (" + r.name + ")");
		}
		// the leader is alive and grown
		Governance g = s.governance;
		if (g.leader != null) {
			assertAliveAdultNow(people.get(g.leader.id), where + ": leader");
			assertNotNull(g.currentTerm(), where + ": the leader has a current term");
			assertEquals(g.leader.id, g.currentTerm().person.id, where + ": current term is the leader's");
		}
		// terms follow one another, each held by someone grown and alive at the time
		double last = -1e9;
		for (int i = 0; i < g.terms.size(); i++) {
			Governance.Term t = g.terms.get(i);
			Scenario.Person p = people.get(t.person.id);
			double from = s(t.from);
			assertTrue(from >= last - 1e-6, where + ": terms overlap at " + t.from);
			assertAdultAt(p, from, where + ": " + t.title + " " + t.person.name + " from " + t.from);
			if (t.to != null) {
				double to = s(t.to);
				assertTrue(to >= from - 1e-6, where + ": term ends before it starts");
				if (!p.isAlive()) {
					assertTrue(to <= s(p.died) + 0.05, where + ": " + p.key + " held office after they were gone");
				}
				last = to;
			} else {
				assertEquals(g.terms.size() - 1, i, where + ": only the last term is open");
			}
		}
		for (Governance.Law l : g.laws) {
			assertTrue(s(l.enacted) <= now, where + ": law from the future");
			if (l.by != null) {
				assertAdultAt(people.get(l.by.id), s(l.enacted), where + ": law-giver " + l.by.name);
			}
		}
		for (Ref r : g.council) {
			assertAliveAdultNow(people.get(r.id), where + ": councillor");
		}
		// groups: founded by grown people; members and leaders are the living
		for (Organization o : s.organizations) {
			assertAdultAt(people.get(o.founder.id), s(o.founded), where + ": founder of " + o.name);
			for (Ref m : o.members) {
				assertAliveAdultNow(people.get(m.id), where + ": member of " + o.name);
			}
			if (o.leader != null) {
				assertTrue(o.members.contains(o.leader), where + ": leader of " + o.name + " is a member");
			}
		}
		// places: founders were alive; keepers are alive now
		for (Establishment e : s.establishments) {
			assertTrue(s(e.founded) <= now, where + ": " + e.name + " founded in the future");
			if (e.founder != null) {
				assertTrue(alive(people.get(e.founder.id), s(e.founded)), where + ": founder of " + e.name + " wasn't alive");
			}
			if (e.keeper != null) {
				assertTrue(e.open(), where + ": a closed place has a keeper");
				assertAliveAdultNow(people.get(e.keeper.id), where + ": keeper of " + e.name);
			}
		}
		// faith: heads are alive, every follower's faith exists, shares add up
		float share = 0;
		for (Faith f : s.faiths) {
			share += f.share;
			if (f.head != null) {
				assertAliveAdultNow(people.get(f.head.id), where + ": head of " + f.name);
			}
		}
		assertEquals(1f, share, 0.01f, where + ": faith shares add up");
		for (Scenario.Person p : v.people) {
			assertNotNull(s.faith(p.faith), where + ": " + p.key + " follows an unknown faith " + p.faith);
		}
		// holidays and events are well-formed and in the past
		assertFalse(s.festivals.isEmpty(), where + ": some holidays");
		for (Festival f : s.festivals) {
			assertTrue(f.valid(), where + ": holiday date " + f.when);
			assertTrue(f.day() <= TODAY.seasonLength(), where + ": holiday day fits the season");
			assertTrue(s(f.since) <= now, where + ": holiday from the future");
		}
		double prev = -1e9;
		for (HistoricalEvent e : s.events) {
			double t = s(e.date);
			assertTrue(t <= now + 1e-6, where + ": event from the future: " + e.line());
			assertTrue(t >= prev - 1e-6, where + ": events are in order");
			prev = t;
		}
		assertEquals(HistoricalEvent.Kind.FOUNDING, s.events.get(0).kind, where + ": history starts with the founding");
		assertEquals(v.founded, s.events.get(0).date, where + ": founded on the founding date");
		// a society survives being saved
		assertEquals(s.toJson(), Society.fromJson(s.toJson()).toJson());
	}

	@Test
	void raidsHaveConsequences() throws Exception {
		int checked = 0;
		for (long seed = 1; seed < 40 && checked < 5; seed++) {
			Scenario.ScenarioVillage v = generate("plains", 14, 60, seed);
			boolean deadlyRaid = v.society.events.stream().anyMatch(e -> e.kind == HistoricalEvent.Kind.RAID && e.deaths > 0
					&& s(e.date) < TODAY.asSeasons() - 5);
			if (!deadlyRaid) {
				continue;
			}
			checked++;
			assertTrue(v.society.organizations.stream().anyMatch(o -> o.kind == Organization.Kind.MILITIA), "a militia forms after a deadly raid");
			assertTrue(v.society.festivals.stream().anyMatch(f -> f.kind == Festival.Kind.REMEMBRANCE), "the dead are remembered");
		}
		assertTrue(checked > 0, "some seed had a deadly raid");
	}

	@Test
	void longHistoriesAreRich() throws Exception {
		Scenario.ScenarioVillage v = generate("plains", 18, 100, 99);
		Society s = v.society;
		assertTrue(s.governance.terms.size() >= 4, "many leaders over a century: " + s.governance.terms.size());
		assertTrue(s.establishments.size() >= 5, "a village grows places: " + s.establishments.size());
		assertTrue(s.events.size() >= 20, "plenty happens: " + s.events.size());
		assertFalse(s.customs.values.isEmpty());
		assertFalse(s.issues.isEmpty(), "something to argue about");
		// people remember their part in it
		Scenario.Person first = v.people.stream().filter(p -> p.key.equals(s.governance.terms.get(0).person.id)).findFirst().orElseThrow();
		assertTrue(first.past.stream().anyMatch(l -> l.contains("Became " + s.governance.terms.get(0).title)), "the first leader's life mentions it");
		// and the living know some lore
		assertTrue(v.people.stream().filter(Scenario.Person::isAlive)
				.anyMatch(p -> p.knowledge.stream().anyMatch(f -> f.key.startsWith("lore:faith:"))), "the faith is known");
	}

	@Test
	void sameSeedSameSociety() throws Exception {
		assertEquals(generate("desert", 10, 40, 5).society.toJson(), generate("desert", 10, 40, 5).society.toJson());
		assertNotEquals(generate("desert", 10, 40, 5).society.toJson(), generate("desert", 10, 40, 6).society.toJson());
	}

	@Test
	void culturesShapeTheirVillages() throws Exception {
		Scenario.ScenarioVillage desert = generate("desert", 10, 30, 3);
		Scenario.ScenarioVillage snow = generate("snow", 10, 30, 3);
		List<String> desertFaiths = template("desert").faiths.stream().map(f -> f.name).toList();
		List<String> snowFaiths = template("snow").faiths.stream().map(f -> f.name).toList();
		assertTrue(desertFaiths.contains(desert.society.mainFaith().name));
		assertTrue(snowFaiths.contains(snow.society.mainFaith().name));
		assertTrue(desert.society.customs.trade > snow.society.customs.trade, "the desert trades more");
	}

	@Test
	void aVillageSeenForTheFirstTimeHasNoInventedPast() throws Exception {
		Scenario.ScenarioVillage v = new Scenario.ScenarioVillage();
		v.name = "Newfold";
		for (int i = 0; i < 6; i++) {
			Scenario.Person p = new Scenario.Person();
			p.key = "p" + i;
			p.given = "P" + i;
			p.family = "Fam" + (i % 2);
			p.born = HistoryGenerator.format(TODAY.asSeasons() - 9 - i * 2, HistoryGeneratorTest.options(1, 1));
			p.profession = "minecraft:farmer";
			v.people.add(p);
		}
		double now = TODAY.asSeasons();
		Society s = SocietyGenerator.populate(v, new SocietyGenerator.Input("Newfold", template("plains"), now - 0.001, now, 10, 30,
				Map.of("minecraft:farmer", "farming"), 4L, true));
		assertEquals("recorded", s.origin);
		assertTrue(s.events.stream().noneMatch(e -> e.kind == HistoricalEvent.Kind.FOUNDING), "no founding story");
		assertNotNull(s.governance.leader, "someone leads");
		assertEquals(1, s.governance.terms.size());
		for (HistoricalEvent e : s.events) {
			assertTrue(s(e.date) <= now + 1e-6, "nothing in the future: " + e.line());
		}
		for (Festival f : s.festivals) {
			assertTrue(s(f.since) <= now + 1e-6, "holidays kept from today, not later: " + f.name + " " + f.since);
		}
		assertTrue(v.people.stream().allMatch(p -> s.faith(p.faith) != null), "everyone has a faith");
	}

		@Test
	void aTinyVillageStillWorks() throws Exception {
		Scenario.ScenarioVillage v = generate("swamp", 1, 5, 11);
		assertNotNull(v.society);
		assertFalse(v.society.events.isEmpty());
	}

	static boolean alive(@Nullable Scenario.Person p, double t) {
		assertNotNull(p);
		double born = s(p.born);
		return born <= t + 1e-6 && (p.isAlive() || t <= s(p.died) + 1e-6);
	}

	static void assertAdultAt(@Nullable Scenario.Person p, double t, String what) {
		assertNotNull(p, what + ": unknown person");
		assertTrue(alive(p, t), what + " wasn't alive then");
		assertTrue(t - s(p.born) >= ADULT - 1e-6, what + " wasn't grown yet (age " + (t - s(p.born)) + ")");
	}

	static void assertAliveAdultNow(@Nullable Scenario.Person p, String what) {
		assertNotNull(p, what + ": unknown person");
		assertTrue(p.isAlive(), what + " " + p.key + " is not alive");
		assertTrue(TODAY.asSeasons() - s(p.born) >= ADULT - 1e-6, what + " " + p.key + " is not grown");
	}
}
