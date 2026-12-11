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
