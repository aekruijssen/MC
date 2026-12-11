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
}
