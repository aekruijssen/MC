package akru.villagers.villager;

import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.social.MemoryType;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChatterTest {
	static Map<Need, Float> fine() {
		Map<Need, Float> m = new EnumMap<>(Need.class);
		for (Need n : Need.values()) {
			m.put(n, 70f);
		}
		return m;
	}

	static Chatter.Scene scene(Map<Need, Float> needs, Set<Trait> traits, List<Chatter.Recent> recent, List<Chatter.Place> places, boolean child,
			float temper, Float leaderOpinion) {
		return new Chatter.Scene("Ada Fenn", "Ashford", child, Mood.CONTENT, List.of(), needs, traits, 0.5f, temper, 0.5f, "farmer", recent, List.of(),
				"Oswin Hale", "Mayor", false, leaderOpinion, 60, Map.of("Stores levy", 50f), List.of(), List.of(), places, false, "the Sun", List.of(
				"A full store is a quiet winter."), "\"Fair fields to you.\"", "Spring", false, null);
	}

	static Chatter.Scene plain() {
		return scene(fine(), EnumSet.noneOf(Trait.class), List.of(), List.of(), false, 0.3f, 10f);
	}

	static long count(Chatter.Scene s, Chatter.Topic t, int n) {
		Random r = new Random(1);
		long c = 0;
		for (int i = 0; i < n; i++) {
			Chatter.Line l = Chatter.pick(s, r);
			c += l != null && l.topic() == t ? 1 : 0;
		}
		return c;
	}

	@Test
	void aHungryVillagerMostlyTalksAboutFood() {
		Map<Need, Float> needs = fine();
		needs.put(Need.HUNGER, 5f);
		Chatter.Scene s = scene(needs, EnumSet.noneOf(Trait.class), List.of(), List.of(), false, 0.3f, 10f);
		assertTrue(count(s, Chatter.Topic.NEED, 200) > 120, "hunger is on their mind");
		assertTrue(count(plain(), Chatter.Topic.NEED, 200) == 0, "a fed villager doesn't complain of it");
	}

	@Test
	void theyTalkAboutWhatHappenedToThem() {
		Chatter.Scene s = scene(fine(), EnumSet.noneOf(Trait.class), List.of(new Chatter.Recent(MemoryType.ATTACKED, "", 1)), List.of(), false, 0.3f, 10f);
		List<Chatter.Line> lines = Chatter.lines(s, new Random(2));
		assertTrue(lines.stream().anyMatch(l -> l.topic() == Chatter.Topic.MEMORY && (l.text().contains("raiders") || l.text().contains("attack")
				|| l.text().contains("shoulder"))), "the raid still frightens them: " + lines);
		Chatter.Scene grief = scene(fine(), EnumSet.noneOf(Trait.class), List.of(new Chatter.Recent(MemoryType.RELATIVE_DIED, "Old Tom", 2)), List.of(), false,
				0.3f, 10f);
		assertTrue(Chatter.lines(grief, new Random(3)).stream().anyMatch(l -> l.text().contains("Old Tom")));
	}

	@Test
	void theyHaveViewsOnOtherVillages() {
		Chatter.Place news = new Chatter.Place("Saltmere", false, 1, "east", null, false, null, null, false, false, false, null, false, null);
		Chatter.Place been = new Chatter.Place("Dunmoor", true, 40, "north", null, false, "Grim Holt", "Warden", false, false, false,
				"they rule by fear there", false, null);
		Chatter.Place port = new Chatter.Place("Gullhaven", false, 30, "west", null, true, null, null, false, false, false, null, false, null);
		Chatter.Place sun = new Chatter.Place("Brightwater", false, 30, "south", "the Moon", false, null, null, false, false, false, null, false, null);
		Chatter.Scene s = scene(fine(), EnumSet.of(Trait.GOSSIP), List.of(), List.of(news, been, port, sun), false, 0.3f, 10f);
		List<Chatter.Line> lines = Chatter.lines(s, new Random(4));
		assertTrue(lines.stream().anyMatch(l -> l.text().contains("Saltmere") && l.text().contains("east")), "news of a new village and where it lies");
		assertTrue(lines.stream().anyMatch(l -> l.text().contains("Grim Holt") && l.text().contains("rule by fear") && l.stance() < 0),
				"what they made of a leader they saw for themselves");
		assertTrue(lines.stream().anyMatch(l -> l.text().contains("Gullhaven") && l.text().contains("port")), "envy of a port");
		assertTrue(lines.stream().anyMatch(l -> l.text().contains("I hear") && l.text().contains("the Moon")), "hearsay of other faiths is vague");
	}

	@Test
	void childrenDontTalkPolitics() {
		Chatter.Scene s = scene(fine(), EnumSet.of(Trait.GREEDY), List.of(), List.of(), true, 0.3f, -80f);
		for (Chatter.Line l : Chatter.lines(s, new Random(5))) {
			assertNotEquals(Chatter.Topic.LEADER, l.topic());
			assertNotEquals(Chatter.Topic.POLICY, l.topic());
		}
		Chatter.Scene adult = scene(fine(), EnumSet.noneOf(Trait.class), List.of(), List.of(), false, 0.3f, -80f);
		assertTrue(Chatter.lines(adult, new Random(5)).stream().anyMatch(l -> l.topic() == Chatter.Topic.LEADER && l.text().contains("Oswin Hale") && l.stance() < 0),
				"a grown-up who can't stand the mayor says so");
	}

	@Test
	void aListenerAgreesArguesOrRows() {
		Chatter.Line l = new Chatter.Line(Chatter.Topic.LEADER, "Mayor Oswin Hale hasn't a clue.", 1, "leader", -1);
		Chatter.Scene calm = scene(fine(), EnumSet.noneOf(Trait.class), List.of(), List.of(), false, 0.2f, -50f);
		Chatter.Scene hot = scene(fine(), EnumSet.noneOf(Trait.class), List.of(), List.of(), false, 0.95f, 50f);
		assertEquals(1, Chatter.reply(l, calm, -1, new Random(6)).how(), "they feel the same");
		assertEquals(-1, Chatter.reply(l, calm, 1, new Random(6)).how(), "a calm disagreement");
		assertEquals(-2, Chatter.reply(l, hot, 1, new Random(6)).how(), "a hothead turns it into a row");
		assertEquals(0, Chatter.reply(Chatter.Line.of(Chatter.Topic.WEATHER, "Rain.", 1), calm, 0, new Random(6)).how(), "small talk");
	}

	@Test
	void greetingsAreSaidAndDoneTheVillagesWay() {
		assertEquals("Fair fields to you.", Chatter.greeting("\"Fair fields to you.\"", "Ashford"));
		assertEquals("*two claps* May your herds grow.", Chatter.greeting("Two claps and \"May your herds grow.\"", "Ashford"));
		assertEquals("*a hand on the heart* Water and shade.", Chatter.greeting("A hand on the heart: \"Water and shade.\"", "Ashford"));
		assertEquals("*a clasp of the forearm* Welcome to Ashford.", Chatter.greeting("A clasp of the forearm.", "Ashford"));
		assertEquals("Welcome to Ashford.", Chatter.greeting(null, "Ashford"));
	}

	@Test
	void theySayWhereTheyreOff() {
		Random r = new Random(7);
		assertNotNull(Chatter.onDuty(Duties.Duty.TAVERN, plain(), null, 11000, r));
		String bed = Chatter.onDuty(Duties.Duty.NONE, plain(), null, 12300, r);
		assertTrue(bed != null && (bed.contains("bed") || bed.contains("night")), bed);
		assertNull(Chatter.onDuty(Duties.Duty.NONE, plain(), null, 3000, r), "no announcement for just pottering about in the day");
		assertTrue(Chatter.onDuty(Duties.Duty.MARKET, plain(), "breads", 6000, r).contains("market"));
	}

	@Test
	void villagersTalkAboutTheirKingdom() {
		Chatter.Scene base = plain();
		java.util.function.Function<Chatter.Group, Chatter.Scene> with = g -> new Chatter.Scene(base.name(), base.village(), false, base.mood(),
				base.moodReasons(), base.needs(), base.traits(), base.warmth(), base.temper(), base.curiosity(), base.profession(), base.recent(),
				base.people(), base.leader(), base.leaderTitle(), false, base.leaderOpinion(), base.legitimacy(), base.policies(), base.matters(),
				List.of(g), base.places(), false, base.homeFaith(), base.sayings(), base.greeting(), base.season(), false, null);
		Chatter.Scene capital = with.apply(new Chatter.Group("Kingdom of Ashford", "Kingdom", "Ashford", null, true));
		Chatter.Scene vassal = with.apply(new Chatter.Group("Kingdom of Ashford", "Kingdom", "Ashford", null, false));
		Random r = new Random(3);
		boolean proud = false;
		boolean under = false;
		for (int i = 0; i < 40; i++) {
			for (Chatter.Line l : Chatter.lines(capital, r)) {
				proud |= l.topic() == Chatter.Topic.GROUP && (l.text().contains("Kingdom of Ashford") || l.text().contains("tribute") || l.text().contains("answers to us"));
			}
			for (Chatter.Line l : Chatter.lines(vassal, r)) {
				under |= l.topic() == Chatter.Topic.GROUP && l.text().contains("Ashford") && !l.text().contains("answers to us");
			}
		}
		assertTrue(proud, "the capital is proud of its realm");
		assertTrue(under, "a vassal village talks of its place under the capital");
	}

	static Chatter.Scene withNews(Chatter.Scene b, List<String> news, List<String> abroad) {
		return new Chatter.Scene(b.name(), b.village(), b.child(), b.mood(), b.moodReasons(), b.needs(), b.traits(), b.warmth(), b.temper(),
				b.curiosity(), b.profession(), b.recent(), b.people(), b.leader(), b.leaderTitle(), b.isLeader(), b.leaderOpinion(), b.legitimacy(),
				b.policies(), b.matters(), b.groups(), b.places(), b.homePort(), b.homeFaith(), b.sayings(), b.greeting(), b.season(), b.raining(),
				b.festival(), news, abroad);
	}

	@Test
	void villagersPassOnTheNewsKeepingNamesAsTheyAre() {
		Chatter.Scene s = withNews(plain(), List.of("Bram Hale was born in Ashford to Ada and Tom Hale."), List.of("Oakvale was abandoned."));
		List<Chatter.Line> lines = new java.util.ArrayList<>();
		Chatter.news(s, lines, new Random(2));
		assertEquals(2, lines.size());
		assertTrue(lines.stream().allMatch(l -> l.topic() == Chatter.Topic.NEWS));
		assertTrue(lines.get(0).text().contains("Bram Hale was born"), lines.get(0).text());
		assertTrue(lines.get(1).text().contains("Oakvale was abandoned."), lines.get(1).text());
		assertTrue(count(s, Chatter.Topic.NEWS, 400) > 40, "news is much talked of");
	}

	@Test
	void childrenTellHomeNewsButNotWorldNews() {
		Chatter.Scene kid = withNews(scene(fine(), EnumSet.noneOf(Trait.class), List.of(), List.of(), true, 0.3f, 10f), List.of("Settlers came."),
				List.of("Oakvale was abandoned."));
		List<Chatter.Line> lines = new java.util.ArrayList<>();
		Chatter.news(kid, lines, new Random(3));
		assertEquals(1, lines.size());
		assertTrue(lines.get(0).text().startsWith("Guess what?") || lines.get(0).text().startsWith("Did you know?"), lines.get(0).text());
	}

	@Test
	void newsIsTheChroniclesLatestLinesWithoutTheirDates() {
		List<String> got = ChatterLife.news(List.of("10Sp1  Old news.", "10Sp4  Ada Fenn took charge of the mill.", "10Sp5  Settlers came: Bo, Cy."), 2);
		assertEquals(List.of("Settlers came: Bo, Cy.", "Ada Fenn took charge of the mill."), got);
		assertTrue(ChatterLife.news(List.of(), 3).isEmpty());
	}

	@Test
	void anyoneWouldRatherSeeThoseTheyLove() {
		VillagerProfile ada = new VillagerProfile(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
		VillagerProfile tom = new VillagerProfile(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
		VillagerProfile kid = new VillagerProfile(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
		VillagerProfile stranger = new VillagerProfile(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
		var r = ada.relationships.getOrCreate(tom.profileId, "Tom");
		r.tags.add(akru.villagers.villager.social.RelationTag.PARTNER);
		r.affinity = 50;
		ada.relationships.getOrCreate(kid.profileId, "Kid").tags.add(akru.villagers.villager.social.RelationTag.CHILD);
		assertTrue(ChatterLife.fondness(ada, tom, false, false) > ChatterLife.fondness(ada, stranger, false, false), "a partner before a stranger");
		assertTrue(ChatterLife.fondness(ada, kid, false, true) >= 0, "a parent goes to their child");
		assertTrue(ChatterLife.fondness(stranger, kid, false, true) < 0, "but grown strangers leave children be");
	}
}
