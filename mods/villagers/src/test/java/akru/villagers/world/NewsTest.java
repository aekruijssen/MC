package akru.villagers.world;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NewsTest {
	/** A line of villages 300 blocks apart on flat land, each knowing its neighbours. */
	static WorldState line(int n) {
		WorldState w = new WorldState();
		for (int i = 1; i <= n; i++) {
			WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(i, i * 300, 0, false));
		}
		return w;
	}

	static Map<Integer, Site> sites(int n, Map<Integer, List<String>> heard) {
		Map<Integer, Site> out = new HashMap<>();
		for (int i = 1; i <= n; i++) {
			Site s = new Site(i, "Village" + i);
			List<String> lines = heard.computeIfAbsent(i, k -> new ArrayList<>());
			s.chronicle = lines::add;
			out.put(i, s);
		}
		return out;
	}

	@Test
	void newsTravelsAlongKnownWaysAtTheSpeedOfTravellers() {
		WorldState w = line(3);
		Map<Integer, List<String>> heard = new HashMap<>();
		Map<Integer, Site> sites = sites(3, heard);
		News.post(w, 1, "A great fire burned the granary.", "2Su4", 10);
		News.spread(w, sites, 10, "2Su4");
		assertTrue(heard.get(2).isEmpty(), "not on the day it happened");
		News.spread(w, sites, 11, "2Su5");
		assertEquals(1, heard.get(2).size());
		assertTrue(heard.get(2).get(0).contains("News from Village1 (2Su4): A great fire"));
		assertTrue(heard.get(2).get(0).startsWith("2Su5"));
		assertTrue(heard.get(3).isEmpty(), "two hops takes another day");
		News.spread(w, sites, 12, "2Su6");
		assertEquals(1, heard.get(3).size());
		assertTrue(heard.get(1).isEmpty(), "never back to where it started");
		News.spread(w, sites, 13, "2Su7");
		assertTrue(w.news.isEmpty(), "done travelling");
	}

	@Test
	void newsFadesAfterAFewHops() {
		WorldState w = line(7);
		Map<Integer, List<String>> heard = new HashMap<>();
		Map<Integer, Site> sites = sites(7, heard);
		News.post(w, 1, "A new mayor was elected.", "1Sp2", 0);
		for (int d = 1; d < 20; d++) {
			News.spread(w, sites, d, "d" + d);
		}
		for (int i = 2; i <= 1 + News.MAX_HOPS; i++) {
			assertEquals(1, heard.get(i).size(), "village " + i);
		}
		for (int i = 2 + News.MAX_HOPS; i <= 7; i++) {
			assertTrue(heard.get(i).isEmpty(), "village " + i + " is too far for the news");
		}
	}

	@Test
	void unknownWaysCarryNoNews() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(2, 1200, 0, false));
		assertFalse(w.edge(1, 2).known, "too far to be neighbours");
		Map<Integer, List<String>> heard = new HashMap<>();
		News.post(w, 1, "Famine.", "1Sp2", 0);
		News.spread(w, sites(2, heard), 5, "1Sp7");
		assertTrue(heard.get(2).isEmpty());
	}
}
