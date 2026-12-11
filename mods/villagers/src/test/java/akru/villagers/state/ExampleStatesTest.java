package akru.villagers.state;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The example states bundled with the mod stay valid as the format grows. */
class ExampleStatesTest {
	@Test
	void examplesParseAndReferToRealPeople() throws Exception {
		Path dir = Path.of("src/main/resources/villagers/example_states");
		assertTrue(Files.isDirectory(dir));
		try (Stream<Path> files = Files.list(dir)) {
			for (Path f : files.filter(p -> p.toString().endsWith(".json")).toList()) {
				Scenario s = ScenarioIO.fromJson(Files.readString(f));
				assertEquals(Scenario.FORMAT_VERSION, s.version, f.toString());
				assertFalse(s.villages.isEmpty(), f.toString());
				for (Scenario.ScenarioVillage v : s.villages) {
					Set<String> keys = new HashSet<>();
					for (Scenario.Person p : v.people) {
						assertTrue(keys.add(p.key), "duplicate key " + p.key);
					}
					if (v.society != null) {
						var society = v.society;
						for (var r : society.refs()) {
							assertTrue(keys.contains(r.id), f + ": society refers to unknown person " + r.id + " (" + r.name + ")");
						}
						for (var fe : society.festivals) {
							assertTrue(fe.valid(), f + ": holiday " + fe.name + " date " + fe.when);
						}
						for (var e : society.events) {
							akru.villagers.core.calendar.CalendarDate.parse(e.date);
							assertNotEquals(akru.villagers.village.society.HistoricalEvent.Kind.OTHER, e.kind, f + ": event kind of " + e.title);
						}
						for (var o : society.organizations) {
							assertTrue(o.hall == null || society.establishment(o.hall) != null, f + ": " + o.name + " meets somewhere unknown");
						}
						for (var t : society.ties) {
							assertNotEquals(t.a, society.partyName(t.a), f + ": unknown party " + t.a);
							assertNotEquals(t.b, society.partyName(t.b), f + ": unknown party " + t.b);
						}
						assertFalse(society.governance.terms.isEmpty(), f + ": leaders");
					}
					for (Scenario.Person p : v.people) {
						for (String parent : p.parents) {
							assertTrue(keys.contains(parent), f + ": " + p.key + " has unknown parent " + parent);
						}
						if (p.partner != null) {
							assertTrue(keys.contains(p.partner), f + ": unknown partner " + p.partner);
						}
						for (Scenario.Relation r : p.relationships) {
							assertTrue(keys.contains(r.to), f + ": unknown relation " + r.to);
						}
						if (p.faith != null && v.society != null) {
							assertNotNull(v.society.faith(p.faith), f + ": " + p.key + " follows unknown faith " + p.faith);
						}
						assertNotNull(p.born, f + ": " + p.key + " needs a birth date");
						akru.villagers.core.calendar.CalendarDate.parse(p.born);
						if (p.died != null) {
							akru.villagers.core.calendar.CalendarDate.parse(p.died);
						}
					}
				}
			}
		}
	}

	@Test
	void theHarbourStateHasADockAlmostBuilt() throws Exception {
		Scenario s = ScenarioIO.fromJson(Files.readString(Path.of("src/main/resources/villagers/example_states/harbour.json")));
		var salt = s.villages.stream().filter(v -> v.key.equals("saltmere")).findFirst().orElseThrow();
		assertNotNull(salt.project);
		assertEquals(akru.villagers.village.build.BuildingKind.DOCK, salt.project.kind);
		assertTrue(salt.project.supplied(), "every material is in");
		assertFalse(salt.project.ready(), "but the last of the work is still to do");
		assertTrue(salt.project.workNeeded - salt.project.work <= 1, "only a little");
		// and a round trip through the state format keeps it
		Scenario back = ScenarioIO.fromJson(ScenarioIO.toJson(s));
		assertEquals(salt.project.work, back.villages.stream().filter(v -> v.key.equals("saltmere")).findFirst().orElseThrow().project.work);
	}

	@Test
	void testStatesPlaceTheirVillagesAndTheirWorldRefersToThem() throws Exception {
		for (String name : ScenarioIO.EXAMPLES) {
			Path f = Path.of("src/main/resources/villagers/example_states/" + name + ".json");
			assertTrue(Files.exists(f), "bundled example " + name + " is listed but missing");
			Scenario s = ScenarioIO.fromJson(Files.readString(f));
			Set<String> villages = new HashSet<>();
			for (Scenario.ScenarioVillage v : s.villages) {
				assertTrue(villages.add(v.key), name + ": duplicate village key " + v.key);
			}
			var world = akru.villagers.world.WorldSection.fromJson(s.world);
			for (var r : world.relations) {
				assertTrue(villages.contains(r.a) && villages.contains(r.b), name + ": relation between unknown villages " + r.a + ", " + r.b);
				assertNotNull(akru.villagers.world.Relation.Status.valueOf(r.status));
				if (r.war != null) {
					assertTrue(r.war.attacker.equals(r.a) || r.war.attacker.equals(r.b), name + ": war attacker " + r.war.attacker);
				}
				if (r.overlord != null) {
					assertTrue(r.overlord.equals(r.a) || r.overlord.equals(r.b), name + ": overlord " + r.overlord);
				}
			}
			for (var reg : world.regions) {
				assertTrue(villages.containsAll(reg.villages), name + ": region " + reg.name);
			}
			if (!name.equals("millbrook")) {
				// the test states are self-contained: every village says where it goes, far enough apart to be separate villages
				for (Scenario.ScenarioVillage a : s.villages) {
					assertNotNull(a.at, name + ": " + a.key + " needs a place");
					for (Scenario.ScenarioVillage b : s.villages) {
						if (a != b) {
							assertTrue(Math.hypot(a.at.x - b.at.x, a.at.z - b.at.z) >= 200, name + ": " + a.key + " and " + b.key + " are too close");
						}
					}
				}
			}
		}
	}
}
