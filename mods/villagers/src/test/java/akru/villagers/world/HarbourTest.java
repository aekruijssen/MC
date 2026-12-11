package akru.villagers.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Docks: voyages from a harbour are cheaper, and a dock gives boats to a village cut off by the sea. */
class HarbourTest {
	/** Land for x < 200, open sea beyond. */
	static final WorldFixtures.Land SHORE = (x, z) -> x < 200 ? new TravelCost.Step(Terrain.PLAIN, 70) : new TravelCost.Step(Terrain.OCEAN, 40);

	@Test
	void eachDockMakesTheVoyageCheaper() {
		double none = TravelCost.sea(1000, 0);
		assertEquals(1000 * TravelCost.SEA_PER_BLOCK + TravelCost.SEA_PORT, none, 1e-9);
		assertEquals(none * TravelCost.HARBOUR, TravelCost.sea(1000, 1), 1e-9);
		assertEquals(none * TravelCost.HARBOUR * TravelCost.HARBOUR, TravelCost.sea(1000, 2), 1e-9);
	}

	@Test
	void buildingADockCheapensItsSeaRoutesOnce() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, SHORE, WorldFixtures.node(1, 0, 0, true));
		WorldFixtures.add(w, SHORE, WorldFixtures.node(2, 1200, 0, true));
		Edge e = w.edge(1, 2);
		assertEquals("by sea", e.route);
		double before = e.cost;
		assertEquals(1, WorldSim.harbour(w, 1));
		assertTrue(w.nodes.get(1).harbour);
		assertEquals(Math.round(TravelCost.sea(e.distance, 1)), e.cost, 1e-9);
		assertTrue(e.cost < before);
		assertEquals(0, WorldSim.harbour(w, 1), "a second dock changes nothing");
		WorldSim.harbour(w, 2);
		assertEquals(Math.round(TravelCost.sea(e.distance, 2)), e.cost, 1e-9, "both ends with docks");
	}

	@Test
	void aDockOpensTheSeaToAVillageThatHadNoBoats() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, SHORE, WorldFixtures.node(1, 0, 0, false)); // up a river, say: no boats yet
		WorldFixtures.add(w, SHORE, WorldFixtures.node(2, 1200, 0, true));
		Edge e = w.edge(1, 2);
		assertFalse(e.passable, e.route);
		assertEquals("cut off by the sea", e.route);
		assertEquals(1, WorldSim.harbour(w, 1));
		assertTrue(e.passable);
		assertEquals("by sea", e.route);
		assertTrue(w.regionsStale);
	}

	@Test
	void aVillageWithADockIsSurveyedAsAHarbour() {
		WorldState w = new WorldState();
		WorldState.Node a = WorldFixtures.node(1, 0, 0, false);
		a.harbour = true;
		WorldFixtures.add(w, SHORE, a);
		WorldFixtures.add(w, SHORE, WorldFixtures.node(2, 1200, 0, true));
		Edge e = w.edge(1, 2);
		assertEquals("by sea", e.route);
		assertEquals(Math.round(TravelCost.sea(e.distance, 1)), e.cost, 1e-9);
	}

	@Test
	void harbourFlagsSurviveSaving() {
		WorldState w = new WorldState();
		WorldState.Node a = WorldFixtures.node(1, 0, 0, true);
		a.harbour = true;
		WorldFixtures.add(w, SHORE, a);
		WorldState back = WorldState.fromJson(w.toJson());
		assertTrue(back.nodes.get(1).harbour);
	}
}
