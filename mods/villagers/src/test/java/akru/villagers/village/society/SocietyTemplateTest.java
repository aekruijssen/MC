package akru.villagers.village.society;

import akru.villagers.core.calendar.Season;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The bundled cultures' society sections are complete and use only known names. */
class SocietyTemplateTest {
	@Test
	void everyCultureHasASociety() throws Exception {
		List<Path> files;
		try (Stream<Path> s = Files.list(Path.of("src/main/resources/data/villagers/villagers/cultures"))) {
			files = s.filter(p -> p.toString().endsWith(".json")).toList();
		}
		assertEquals(7, files.size());
		for (Path file : files) {
			var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			assertTrue(json.has("society"), file + " has a society section");
			SocietyTemplate t = SocietyTemplate.parse(json.getAsJsonObject("society"));
			String where = file.getFileName().toString();
			assertTrue(t.faiths.size() >= 2, where + ": two faiths (one can split off)");
			for (Faith f : t.faiths) {
				assertFalse(f.tenets.isEmpty(), where + ": " + f.name + " has tenets");
				assertNotNull(f.focus, where + ": " + f.name + " has a known focus");
			}
			assertTrue(t.festivals.size() >= 3, where + ": holidays");
			List<String> faithNames = t.faiths.stream().map(f -> f.name).toList();
			for (Festival f : t.festivals) {
				assertTrue(f.valid(), where + ": " + f.name + " date " + f.when);
				assertNotNull(f.kind, where + ": " + f.name + " kind");
				if (f.faith != null) {
					assertTrue(faithNames.contains(f.faith), where + ": " + f.name + " belongs to a known faith");
				}
			}
			for (String v : t.values.keySet()) {
				assertNotNull(CultureValue.byId(v), where + ": value " + v);
			}
			for (String g : t.governments.keySet()) {
				assertNotNull(LenientEnums.parse(GovernmentType.class, g), where + ": government " + g);
			}
			for (String g : t.leaderTitles.keySet()) {
				assertNotNull(LenientEnums.parse(GovernmentType.class, g), where + ": title for " + g);
			}
			for (String h : t.hazards) {
				assertNotNull(LenientEnums.parse(HistoricalEvent.Kind.class, h), where + ": hazard " + h);
			}
			assertFalse(t.laws.isEmpty(), where + ": laws");
			assertFalse(t.tavernWords.isEmpty(), where + ": tavern names");
			assertNotNull(t.customs.marriage, where + ": customs");
		}
	}

	@Test
	void missingPartsComeFromTheDefault() {
		SocietyTemplate t = SocietyTemplate.fromCulture(JsonParser.parseString("{\"society\": {\"values\": {\"martial\": 0.9}}}").getAsJsonObject());
		assertEquals(0.9f, t.value(CultureValue.MARTIAL), 1e-6);
		assertEquals(SocietyTemplate.DEFAULT.value(CultureValue.COMMUNITY), t.value(CultureValue.COMMUNITY), 1e-6);
		assertFalse(t.faiths.isEmpty());
		assertFalse(t.festivals.isEmpty());
		assertSame(SocietyTemplate.DEFAULT, SocietyTemplate.fromCulture(JsonParser.parseString("{}").getAsJsonObject()));
		assertEquals(Season.FALL, SocietyTemplate.DEFAULT.festivals.get(0).season());
	}
}
