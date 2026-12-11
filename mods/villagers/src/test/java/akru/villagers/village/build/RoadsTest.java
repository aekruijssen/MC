package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoadsTest {
	@Test
	void linesCanBeWalkedSideToSide() {
		for (int[] end : new int[][]{{10, 3}, {-7, 12}, {0, -9}, {5, 5}, {-13, -4}, {0, 0}}) {
			List<int[]> line = Roads.line(2, 1, 2 + end[0], 1 + end[1]);
			assertArrayEquals(new int[]{2, 1}, line.get(0));
			assertArrayEquals(new int[]{2 + end[0], 1 + end[1]}, line.get(line.size() - 1));
			assertEquals(Math.abs(end[0]) + Math.abs(end[1]) + 1, line.size(), "no corner-cutting, no doubling back");
			for (int i = 1; i < line.size(); i++) {
				int dx = Math.abs(line.get(i)[0] - line.get(i - 1)[0]);
				int dz = Math.abs(line.get(i)[1] - line.get(i - 1)[1]);
				assertEquals(1, dx + dz);
			}
		}
		// and it keeps near the straight line
		for (int[] c : Roads.line(0, 0, 20, 10)) {
			assertTrue(Math.abs(c[0] * 10 - c[1] * 20) / Math.hypot(20, 10) <= 1.0, c[0] + "," + c[1]);
		}
	}

	@Test
	void doorPathsRunToTheCentreOnce() {
		Roads r = new Roads();
		assertTrue(r.planDoor(10, 0, 0, 0));
		assertFalse(r.planDoor(10, 0, 0, 0), "planned once");
		assertEquals(10 - 2, r.todo.size(), "stops short of the centre");
		assertEquals(10, r.next().x, "starts at the door");
		assertTrue(r.todo.stream().allMatch(s -> s.joins && s.kind == Roads.Kind.PATH));
		assertTrue(r.planDoor(0, 30, 0, 0));
		r.done(true);
		assertEquals(1, r.laid);
		r.joined("door:10,0");
		assertTrue(r.todo.stream().allMatch(s -> s.road.equals("door:0,30")), "the rest of a joined path is dropped");
		Roads far = new Roads();
		far.planDoor(200, 0, 0, 0);
		assertTrue(far.todo.isEmpty(), "a building out in the fields gets no path");
	}

	@Test
	void trailsHaveASignpostAndLamps() {
		Roads r = new Roads();
		assertTrue(r.planTrail(3, "Saltmere", 0, 0, 400, 0, 400));
		assertFalse(r.planTrail(3, "Saltmere", 0, 0, 400, 0, 400));
		Roads.Step sign = r.todo.get(0);
		assertEquals(Roads.Kind.SIGN, sign.kind);
		assertEquals("Saltmere\n400 blocks", sign.text);
		assertEquals(Roads.EDGE, sign.x, 1);
		assertNotEquals(0, sign.z, "beside the trail, not on it");
		assertEquals(-90f, sign.yaw, 0.01, "pointing east");
		long paths = r.todo.stream().filter(s -> s.kind == Roads.Kind.PATH).count();
		assertEquals(Roads.REACH - Roads.EDGE + 1, paths);
		long lamps = r.todo.stream().filter(s -> s.kind == Roads.Kind.LAMP).count();
		assertEquals((Roads.REACH - Roads.EDGE) / Roads.LAMP_EVERY, lamps);
		assertTrue(r.todo.stream().noneMatch(s -> s.joins), "a trail doesn't stop at the village's paths");
		// a near neighbour: halfway only
		Roads near = new Roads();
		near.planTrail(4, "Ashmoor", 0, 0, 0, 100, 100);
		assertEquals(50, near.todo.stream().filter(s -> s.kind == Roads.Kind.PATH).mapToInt(s -> s.z).max().orElse(0));
		assertEquals(0f, Roads.yaw(0, 1), 0.01);
		Roads tooNear = new Roads();
		assertFalse(tooNear.planTrail(5, "Next door", 0, 0, 30, 0, 30));
	}

	@Test
	void planningStopsWhenThereIsTooMuchToDo() {
		Roads r = new Roads();
		int i = 0;
		while (r.todo.size() < Roads.MAX_PENDING) {
			r.planTrail(i, "V" + i, 0, 0, 1000, i * 37, 1000);
			i++;
		}
		assertFalse(r.planTrail(9999, "One more", 0, 0, 0, 1000, 1000));
		assertFalse(r.planned.contains("to:9999"), "and remembers to plan it later");
	}
}
