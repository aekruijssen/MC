package akru.villagers.world;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TravelCostTest {
	static List<TravelCost.Step> steps(Terrain t, int n, int height) {
		return new ArrayList<>(Collections.nCopies(n, new TravelCost.Step(t, height)));
	}

	static Edge apply(List<TravelCost.Step> steps, double d, boolean coastal) {
		Edge e = new Edge();
		TravelCost.apply(e, steps, d, coastal);
		return e;
	}

	@Test
	void flatLandCostsItsLength() {
		Edge e = apply(steps(Terrain.PLAIN, 20, 70), 320, false);
		assertEquals(320, e.cost, 1);
		assertTrue(e.passable);
		assertEquals("overland", e.route);
		assertEquals(1, e.travelDays());
	}

	@Test
	void mountainsCostFarMoreThanPlains() {
		List<TravelCost.Step> s = steps(Terrain.PLAIN, 20, 70);
		for (int i = 6; i < 14; i++) {
			s.set(i, new TravelCost.Step(Terrain.MOUNTAIN, i % 2 == 0 ? 150 : 180));
		}
		Edge e = apply(s, 320, false);
		assertTrue(e.cost > 320 * 3, "mountain way cost " + e.cost);
		assertEquals("over the mountains", e.route);
		assertEquals(0.4f, e.mountain, 1e-6);
	}

	@Test
	void travellingAlongARiverIsCheapButCrossingOneIsNot() {
		Edge along = apply(steps(Terrain.RIVER, 20, 62), 320, false);
		assertTrue(along.cost < 320, "along " + along.cost);
		assertEquals("along the river", along.route);
		List<TravelCost.Step> s = steps(Terrain.PLAIN, 20, 62);
		s.set(10, new TravelCost.Step(Terrain.RIVER, 62));
		Edge across = apply(s, 320, false);
		assertTrue(across.cost > 320, "a crossing costs more than plain land: " + across.cost);
	}

	@Test
	void theSeaCutsOffLandRoutesButCoastsHaveBoats() {
		List<TravelCost.Step> s = steps(Terrain.PLAIN, 20, 70);
		for (int i = 5; i < 15; i++) {
			s.set(i, new TravelCost.Step(Terrain.OCEAN, 40));
		}
		Edge inland = apply(s, 600, false);
		assertFalse(inland.passable);
		assertEquals("cut off by the sea", inland.route);
		Edge coast = apply(s, 600, true);
		assertTrue(coast.passable);
		assertEquals("by sea", coast.route);
		assertEquals(600 * TravelCost.SEA_PER_BLOCK + TravelCost.SEA_PORT, coast.cost, 1);
	}

	@Test
	void aNarrowStraitCanBeCrossed() {
		List<TravelCost.Step> s = steps(Terrain.PLAIN, 20, 70);
		s.set(10, new TravelCost.Step(Terrain.OCEAN, 40));
		assertTrue(apply(s, 320, false).passable);
	}

	@Test
	void forestsAndSwampsAreSlowerThanPlains() {
		double plain = apply(steps(Terrain.PLAIN, 20, 70), 320, false).cost;
		Edge forest = apply(steps(Terrain.FOREST, 20, 70), 320, false);
		Edge swamp = apply(steps(Terrain.SWAMP, 20, 70), 320, false);
		assertTrue(plain < forest.cost && forest.cost < swamp.cost);
		assertEquals("through the forest", forest.route);
	}

	@Test
	void steepGroundCostsMore() {
		List<TravelCost.Step> hills = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			hills.add(new TravelCost.Step(Terrain.PLAIN, i % 2 == 0 ? 70 : 85));
		}
		assertTrue(apply(hills, 320, false).cost > apply(steps(Terrain.PLAIN, 20, 70), 320, false).cost + 1000);
	}

	@Test
	void terrainIsClassifiedFromBiomeAndHeight() {
		assertEquals(Terrain.OCEAN, Terrain.classify(true, false, false, false, false, false, false, false, 40));
		assertEquals(Terrain.RIVER, Terrain.classify(false, true, false, false, false, false, false, false, 62));
		assertEquals(Terrain.MOUNTAIN, Terrain.classify(false, false, false, false, true, false, false, false, 140), "high forest is mountain");
		assertEquals(Terrain.MOUNTAIN, Terrain.classify(false, false, false, true, false, false, false, false, 90));
		assertEquals(Terrain.SWAMP, Terrain.classify(false, false, false, false, true, true, false, false, 63));
		assertEquals(Terrain.FOREST, Terrain.classify(false, false, false, false, true, false, false, true, 75));
		assertEquals(Terrain.SNOW, Terrain.classify(false, false, false, false, false, false, false, true, 75));
		assertEquals(Terrain.DESERT, Terrain.classify(false, false, false, false, false, false, true, false, 70));
		assertEquals(Terrain.PLAIN, Terrain.classify(false, false, false, false, false, false, false, false, 70));
	}
}
