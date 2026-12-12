package akru.villagers.world;

import akru.villagers.village.society.Governance;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** Kingdoms: proclaimed by conquest or by a union of allies, keeping the peace within, sharing law, and falling apart. */
class KingdomsTest {
	final WorldState w = new WorldState();
	final Map<Integer, Site> sites = new TreeMap<>();
	final List<String> lines = new ArrayList<>();

	Site site(int id, String name, int population) {
		Site s = new Site(id, name);
		s.population = population;
		s.chronicle = l -> lines.add(name + ": " + l);
		sites.put(id, s);
		return s;
	}

	Relation rel(int a, int b) {
		return w.relationOrNew(a, b, "d0");
	}

	@Test
	void aConquerorWithTwoVassalsProclaimsAKingdom() {
		site(1, "Ashford", 30);
		site(2, "Brook", 10);
		site(3, "Cley", 10);
		rel(1, 2).overlord = 1;
		Kingdoms.season(w, sites, "d30", new Random(1));
		assertTrue(w.kingdoms.isEmpty(), "one vassal isn't a realm");
		rel(1, 3).overlord = 1;
		Kingdoms.season(w, sites, "d60", new Random(1));
		assertEquals(1, w.kingdoms.size());
		Kingdom k = w.kingdoms.get(0);
		assertEquals(1, k.capital);
		assertEquals(List.of(1, 2, 3), k.members);
		assertEquals("conquest", k.how);
		assertTrue(k.name.contains("Ashford"), k.name);
		assertTrue(k.coin.startsWith("Ashford "), k.coin);
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("by right of conquest")));
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("Brook: ") && l.contains("came into the " + k.name)));
		assertTrue(Kingdoms.together(w, 2, 3));
		assertFalse(Kingdoms.together(w, 2, 4));
		// a vassal's vassal is in the realm too
		site(4, "Dunmore", 5);
		rel(2, 4).overlord = 2;
		Kingdoms.season(w, sites, "d90", new Random(1));
		assertTrue(k.has(4));
		assertEquals(1, w.kingdoms.size(), "not a second realm for Brook");
	}

	@Test
	void warmAlliesSwearFealtyToTheBiggestOfThem() {
		Site a = site(1, "Ashford", 30);
		a.boldness = 1;
		site(2, "Brook", 10);
		site(3, "Cley", 12);
		for (int o : new int[]{2, 3}) {
			Relation r = rel(1, o);
			r.treaties.add(Relation.Treaty.ALLIANCE);
			r.opinion = 80;
			r.trust = 80;
		}
		Random r = new Random(7);
		for (int i = 0; i < 40 && w.kingdoms.isEmpty(); i++) {
			Kingdoms.season(w, sites, "d" + i, r);
		}
		assertEquals(1, w.kingdoms.size(), "a union in time");
		Kingdom k = w.kingdoms.get(0);
		assertEquals("union", k.how);
		assertEquals(1, k.capital);
		assertEquals(1, (int) rel(1, 2).overlord, "Brook swore fealty");
		assertEquals(1, (int) rel(1, 3).overlord);
	}

	@Test
	void noUnionWithoutEnoughTrustOrPeople() {
		site(1, "Ashford", 30);
		site(2, "Brook", 10);
		site(3, "Cley", 12);
		for (int o : new int[]{2, 3}) {
			Relation r = rel(1, o);
			r.treaties.add(Relation.Treaty.ALLIANCE);
			r.opinion = 80;
			r.trust = 30;
		}
		Random r = new Random(7);
		for (int i = 0; i < 60; i++) {
			Kingdoms.season(w, sites, "d" + i, r);
		}
		assertTrue(w.kingdoms.isEmpty(), "allies who don't trust it won't bow");
		sites.get(1).population = 5;
		rel(1, 2).trust = 90;
		rel(1, 3).trust = 90;
		for (int i = 0; i < 60; i++) {
			Kingdoms.season(w, sites, "d" + i, r);
		}
		assertTrue(w.kingdoms.isEmpty(), "nor to a village smaller than they are");
	}

	@Test
	void membersTakeUpTheCapitalsLawsOneASeason() {
		Site a = site(1, "Ashford", 30);
		Site b = site(2, "Brook", 10);
		site(3, "Cley", 10);
		rel(1, 2).overlord = 1;
		rel(1, 3).overlord = 1;
		for (String n : new String[]{"Lantern law", "Forest law"}) {
			Governance.Law l = new Governance.Law();
			l.name = n;
			l.text = n;
			a.laws.add(l);
		}
		Kingdoms.season(w, sites, "d30", new Random(1));
		assertEquals(1, b.laws.size());
		assertEquals("Lantern law", b.laws.get(0).name);
		assertTrue(b.laws.get(0).why.contains("Kingdom") || b.laws.get(0).why.contains("Realm") || b.laws.get(0).why.contains("Crown")
				|| b.laws.get(0).why.contains("Lordship"));
		Kingdoms.season(w, sites, "d60", new Random(1));
		Kingdoms.season(w, sites, "d90", new Random(1));
		assertEquals(2, b.laws.size(), "and no law twice");
	}

	@Test
	void theRealmKeepsThePeaceWithinAndStandsTogether() {
		site(1, "Ashford", 30);
		site(2, "Brook", 10);
		site(3, "Cley", 10);
		rel(1, 2).overlord = 1;
		rel(1, 3).overlord = 1;
		Kingdoms.season(w, sites, "d30", new Random(1));
		assertTrue(Conflict.allies(w, 2).contains(3), "fellow members stand by each other");
		assertTrue(Conflict.allies(w, 2).contains(1));
	}

	@Test
	void aRealmFallsWhenItsVassalsBreakAway() {
		site(1, "Ashford", 30);
		site(2, "Brook", 10);
		site(3, "Cley", 10);
		rel(1, 2).overlord = 1;
		rel(1, 3).overlord = 1;
		Kingdoms.season(w, sites, "d30", new Random(1));
		rel(1, 2).overlord = null; // a rebellion won
		Kingdoms.season(w, sites, "d60", new Random(1));
		assertEquals(1, w.kingdoms.size());
		assertFalse(w.kingdoms.get(0).has(2));
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("Brook broke away")));
		rel(1, 3).overlord = null;
		Kingdoms.season(w, sites, "d90", new Random(1));
		assertTrue(w.kingdoms.isEmpty());
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("fell apart")));
	}

	@Test
	void realmsAreSavedWithTheWorld() {
		site(1, "Ashford", 30);
		site(2, "Brook", 10);
		site(3, "Cley", 10);
		rel(1, 2).overlord = 1;
		rel(1, 3).overlord = 1;
		Kingdoms.season(w, sites, "d30", new Random(1));
		WorldState back = WorldState.GSON.fromJson(WorldState.GSON.toJson(w), WorldState.class);
		assertEquals(1, back.kingdoms.size());
		assertEquals(w.kingdoms.get(0).name, back.kingdoms.get(0).name);
		assertEquals(List.of(1, 2, 3), back.kingdoms.get(0).members);
	}

	/** Ashford with two vassals, a realm, each with a leader and a treasury. */
	Kingdom realm() {
		Site a = site(1, "Ashford", 30);
		Site b = site(2, "Brook", 10);
		Site c = site(3, "Cley", 10);
		a.leaderName = "Ada Fenn";
		a.leader = "Mayor Ada Fenn";
		for (Site s : List.of(a, b, c)) {
			s.economy = akru.villagers.village.economy.Economy.starting(s.population, 0.5);
			s.economy.treasury = 100;
		}
		rel(1, 2).overlord = 1;
		rel(1, 3).overlord = 1;
		Kingdoms.season(w, sites, "d30", new Random(1));
		return w.kingdoms.get(0);
	}

	@Test
	void theCapitalsLeaderIsCrownedAndSucceededByTheNext() {
		Kingdom k = realm();
		assertEquals("Ada Fenn", k.ruler, "not \"Mayor Ada Fenn\"");
		assertFalse(k.rulerTitle.isEmpty());
		assertEquals("d30", k.reignSince);
		sites.get(1).leaderName = "Bo Hale";
		Kingdoms.season(w, sites, "d60", new Random(1));
		assertEquals("Bo Hale", k.ruler);
		assertEquals(List.of("Ada Fenn, d30 to d60"), k.rulers);
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("Bo Hale succeeded Ada Fenn as " + k.rulerTitle)), String.join("\n", w.chronicle));
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("Cley: ") && l.contains("succeeded")), "every member hears of it");
	}

	@Test
	void membersPayTheCrownItsTaxesButNotTheCapital() {
		Kingdom k = realm();
		double before = k.treasury;
		Kingdoms.season(w, sites, "d60", new Random(1));
		assertEquals(100 * Kingdoms.TAX * 2, k.lastTaxes, 1e-6, "two members' taxes");
		assertEquals(before + k.lastTaxes, k.treasury, 1e-6);
		assertEquals(100, sites.get(1).economy.treasury, 1e-6, "the capital keeps its own");
		assertEquals(100 * (1 - Kingdoms.TAX), sites.get(2).economy.treasury, 1e-6);
	}

	@Test
	void theCrownRelievesAHungryMember() {
		Kingdom k = realm();
		k.treasury = 50;
		var e = sites.get(3).economy;
		for (var g : akru.villagers.village.economy.Good.values()) {
			if (g.food()) {
				e.stock.put(g, 0.0);
				e.demand.put(g, 2.0); // eating, with nothing in store
			}
		}
		double before = e.treasury;
		Kingdoms.season(w, sites, "d60", new Random(1));
		assertTrue(k.lastRelief > 0, "relief sent");
		assertTrue(e.treasury > before * (1 - Kingdoms.TAX), "Cley's treasury is the better for it");
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("Cley: ") && l.contains("to relieve Cley's hunger")));
	}

	@Test
	void atASuccessionABoldMembersLeaderMayClaimTheCrownAndSplitTheRealm() {
		Kingdom k = realm();
		Site brook = sites.get(2);
		brook.leaderName = "Cy Marsh";
		brook.boldness = 0.9f;
		brook.population = 200; // far the stronger
		sites.get(1).leaderName = "Bo Hale";
		Kingdoms.season(w, sites, "d60", akru.villagers.village.society.IntrigueTest.rolls(0, 0));
		assertEquals("Bo Hale", k.ruler, "the succession stands");
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("Cy Marsh of Brook claimed the crown")), String.join("\n", w.chronicle));
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("broke from the " + k.name)));
		assertNull(rel(1, 2).overlord, "Brook owes fealty no more");
		Kingdoms.season(w, sites, "d90", new Random(1));
		assertFalse(k.has(2));
	}

	@Test
	void aClaimThatFailsLeavesTheRealmWhole() {
		Kingdom k = realm();
		sites.get(2).leaderName = "Cy Marsh";
		sites.get(1).leaderName = "Bo Hale";
		Kingdoms.season(w, sites, "d60", akru.villagers.village.society.IntrigueTest.rolls(0, 0.99));
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("stood by Bo Hale")), String.join("\n", w.chronicle));
		assertEquals(Integer.valueOf(1), rel(1, 2).overlord);
		assertTrue(k.has(2));
		assertNull(Kingdoms.pretender(w, k, sites, "Bo Hale", "d61", akru.villagers.village.society.IntrigueTest.rolls(0.99)), "most successions pass quietly");
	}
}
