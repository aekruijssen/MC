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
}
