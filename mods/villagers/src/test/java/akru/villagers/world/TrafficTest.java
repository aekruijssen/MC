package akru.villagers.world;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TrafficTest {
	@Test
	void busierWithTradeAndQuietBetweenEnemies() {
		double quiet = Traffic.chance(Relation.Status.PEACE, 0);
		double busy = Traffic.chance(Relation.Status.PEACE, Traffic.BUSY_TRADE * 3);
		assertEquals(Traffic.BASE, quiet, 1e-9);
		assertEquals(Traffic.BASE + Traffic.TRADE_BONUS, busy, 1e-9);
		assertTrue(Traffic.chance(Relation.Status.TENSION, 100) < Traffic.chance(Relation.Status.PEACE, 100));
		assertTrue(Traffic.chance(Relation.Status.EMBARGO, 100) < Traffic.chance(Relation.Status.TENSION, 100));
		assertEquals(0, Traffic.chance(Relation.Status.WAR, 1000));
		assertEquals(0, Traffic.chance(Relation.Status.SKIRMISHES, 1000));
		// not overboard: even the busiest route sends someone every few minutes, not every few seconds
		assertTrue(busy < 0.1);
	}

	@Test
	void boatsBySeaWalkersByLand() {
		assertEquals(Traffic.Kind.BOAT, Traffic.kind(true, 0.1));
		Set<Traffic.Kind> land = new HashSet<>();
		for (double r = 0; r < 1; r += 0.05) {
			land.add(Traffic.kind(false, r));
		}
		assertEquals(Set.of(Traffic.Kind.PEDDLER, Traffic.Kind.CARAVAN), land);
		assertEquals("Boat bound for Saltmere", Traffic.name(Traffic.Kind.BOAT, true, "Saltmere"));
		assertEquals("Peddler from Ashmoor", Traffic.name(Traffic.Kind.PEDDLER, false, "Ashmoor"));
	}

	@Test
	void boatsSteerForTheirMarkAndRoundTheLand() {
		assertEquals(0f, Sailing.bearing(0, 0, 0, 10), 0.01, "south");
		assertEquals(-90f, Sailing.bearing(0, 0, 10, 0), 0.01, "east");
		assertEquals(90f, Sailing.bearing(0, 0, -10, 0), 0.01, "west");
		// open sea: straight for it
		assertEquals(-90f, Sailing.steer(0, 0, 50, 0, (x, z) -> true), 0.01);
		// an island dead ahead (east): turn off by 30 degrees
		float h = Sailing.steer(0.5, 0.5, 50, 0.5, (x, z) -> !(x >= 1 && x <= 3 && z == 0));
		assertEquals(30f, Math.abs(Math.abs(h) - 90f), 0.01, "turned 30 degrees: " + h);
		// boxed in
		assertTrue(Float.isNaN(Sailing.steer(0, 0, 50, 0, (x, z) -> false)));
		// turning is gradual and the short way round
		assertEquals(Sailing.TURN, Sailing.turn(0, 90), 0.01);
		assertEquals(-170f - Sailing.TURN, Sailing.turn(-170, 170), 0.01, "the short way round, through north");
		double[] v = Sailing.velocity(-90f, 1);
		assertEquals(1, v[0], 1e-6);
		assertEquals(0, v[1], 1e-6);
	}
}
