package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RoadsTest {
	static List<int[]> straight(int n) {
		List<int[]> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			out.add(new int[]{i, 0});
		}
		return out;
	}

	@Test
	void linesCanBeWalkedEveryStepTouchingTheLast() {
		List<int[]> line = Roads.line(0, 0, 7, -3);
		assertArrayEquals(new int[]{0, 0}, line.get(0));
		assertArrayEquals(new int[]{7, -3}, line.get(line.size() - 1));
		for (int i = 1; i < line.size(); i++) {
			int[] a = line.get(i - 1);
			int[] b = line.get(i);
			assertEquals(1, Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]), "touches along a side");
		}
	}

	@Test
	void aLaneIsPlannedOnceAndOnlyMeetsARoadAfterLeavingTheDoor() {
		Roads r = new Roads();
		assertTrue(r.planStreet("door:1,1", straight(10), 1, true, 0));
		assertFalse(r.planStreet("door:1,1", straight(10), 1, true, 0), "once per door");
		assertEquals(10, r.todo.size());
		for (int i = 0; i < Roads.OWN_STEPS; i++) {
			assertFalse(r.todo.get(i).joins, "the door's own step may already be path");
		}
		assertTrue(r.todo.get(Roads.OWN_STEPS).joins);
		r.joined("door:1,1");
		assertFalse(r.busy());
	}

	@Test
	void aMainStreetIsTwoWideWithLampsBesideIt() {
		Roads r = new Roads();
		r.planStreet("street:to:2", straight(40), 2, false, Roads.STREET_LAMP_EVERY);
		long paths = r.todo.stream().filter(s -> s.kind == Roads.Kind.PATH).count();
		assertEquals(80, paths, "two blocks wide");
		Set<Integer> rows = new HashSet<>();
		r.todo.stream().filter(s -> s.kind == Roads.Kind.PATH).forEach(s -> rows.add(s.z));
		assertEquals(2, rows.size(), "side by side");
		List<Roads.Step> lamps = r.todo.stream().filter(s -> s.kind == Roads.Kind.LAMP).toList();
		assertEquals(3, lamps.size(), "every twelve blocks, not at the ends");
		for (Roads.Step l : lamps) {
			assertFalse(rows.contains(l.z), "beside the street, not on it");
		}
	}

	@Test
	void aTrailStartsWithASignpostBesideItPointingTheWay() {
		Roads r = new Roads();
		assertTrue(r.planTrail("to:3", straight(60), 2, "Saltmere\n420 blocks"));
		assertTrue(r.todo.isEmpty(), "trails are for the road crews, not the builders");
		Roads.Step sign = r.trail.get(0);
		assertEquals(Roads.Kind.SIGN, sign.kind);
		assertEquals("Saltmere\n420 blocks", sign.text);
		assertNotEquals(0, sign.z, "beside the trail");
		assertEquals(Roads.yaw(1, 0), sign.yaw, 0.01, "pointing along it");
		assertTrue(r.trail.stream().anyMatch(s -> s.kind == Roads.Kind.LAMP));
		assertFalse(r.planTrail("to:3", straight(60), 2, null), "once per village");
	}

	@Test
	void oldPlansAreDroppedForNewOnes() {
		Roads r = new Roads();
		r.version = 0;
		r.planned.add("door:1,1");
		r.todo.add(Roads.Step.of(0, 0, Roads.Kind.PATH, "door:1,1", true));
		r.laid = 12;
		assertTrue(r.upgrade());
		assertTrue(r.planned.isEmpty());
		assertTrue(r.todo.isEmpty());
		assertEquals(12, r.laid, "what's laid stays laid");
		assertFalse(r.upgrade());
	}
}
