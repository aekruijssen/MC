package akru.villagers.world;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RegionsTest {
	static Map<Integer, Site> sites(int... ids) {
		Map<Integer, Site> out = new HashMap<>();
		Random r = new Random(1);
		String[] names = {"", "Willowmere", "Ashford", "Brookhollow", "Duneholm", "Saltreach", "Kestrel Rock", "Isleby"};
		for (int id : ids) {
			Site s = WorldFixtures.site(id, names[id], "plains", "the Old Way", Map.of(), r);
			s.population = 10 * id;
			out.put(id, s);
		}
		return out;
	}

	@Test
	void mountainsAndSeaDivideRegions() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(2, 350, 5, false));
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(3, 700, -5, false));
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(4, 1500, 0, false));
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(5, 1850, 100, false));
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(6, 2900, 0, true));
		Regions.update(w, sites(1, 2, 3, 4, 5, 6), "1Sp1");
		assertEquals(3, w.regions.size(), () -> w.regions.stream().map(r -> r.name + r.villages).toList().toString());
		assertEquals(w.nodes.get(1).region, w.nodes.get(3).region);
		assertEquals(w.nodes.get(4).region, w.nodes.get(5).region);
		assertNotEquals(w.nodes.get(1).region, w.nodes.get(4).region);
		assertNotEquals(w.nodes.get(5).region, w.nodes.get(6).region);
		Region valley = w.regionOf(1);
		assertEquals("the Brookhollow Valley", valley.name, "named for its biggest village and its river");
		assertEquals("the Kestrel Coast", w.regionOf(6).name, "a lone village by the sea");
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("the Brookhollow Valley was first recorded")));
		assertFalse(w.regionsStale);
	}

	@Test
	void regionsKeepTheirNamesAsVillagesJoin() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(2, 350, 5, false));
		Map<Integer, Site> sites = sites(1, 2, 3);
		Regions.update(w, sites, "1Sp1");
		Region before = w.regionOf(1);
		String name = before.name;
		int id = before.id;
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(3, 700, -5, false));
		Regions.update(w, sites, "1Su1");
		Region after = w.regionOf(3);
		assertEquals(id, after.id);
		assertEquals(name, after.name, "the bigger newcomer doesn't rename the region");
		assertTrue(after.history.stream().anyMatch(l -> l.contains("Brookhollow became part of")));
		assertEquals(1, w.regions.size());
	}

	@Test
	void sameNamesGetNumbered() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(2, 5000, 0, false));
		Map<Integer, Site> sites = sites(1, 2);
		sites.put(2, new Site(2, "Willowmere"));
		Regions.update(w, sites, "1Sp1");
		assertEquals(2, w.regions.size());
		assertNotEquals(w.regions.get(0).name, w.regions.get(1).name);
		assertTrue(w.regions.stream().anyMatch(r -> r.name.endsWith(" II")));
	}
}
