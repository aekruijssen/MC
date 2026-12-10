package akru.villagers.villager.skills;

import akru.villagers.villager.personality.Trait;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SpecialisationsTest {
	@Test
	void parsesNamesAndTraitHints() {
		var map = Specialisations.parse(JsonParser.parseString(
				"{\"minecraft:farmer\": [\"Orchardist\", {\"name\": \"Herbalist\", \"traits\": [\"green_thumb\", \"not_a_trait\"]}]}").getAsJsonObject());
		List<Specialisations.Option> options = map.get("minecraft:farmer");
		assertEquals(2, options.size());
		assertEquals(Set.of(), options.get(0).traits());
		assertEquals(Set.of(Trait.GREEN_THUMB), options.get(1).traits());
	}

	@Test
	void traitsMakeASpecialisationLikelier() {
		List<Specialisations.Option> options = List.of(new Specialisations.Option("Orchardist", Set.of()),
				new Specialisations.Option("Herbalist", Set.of(Trait.GREEN_THUMB)));
		Random r = new Random(4);
		int herbalists = 0;
		for (int i = 0; i < 1000; i++) {
			if ("Herbalist".equals(Specialisations.choose(options, Set.of(Trait.GREEN_THUMB), r))) {
				herbalists++;
			}
		}
		assertTrue(herbalists > 700, "green thumbs mostly become herbalists: " + herbalists);
		assertNull(Specialisations.choose(List.of(), Set.of(), r));
	}

	@Test
	void everyVanillaProfessionHasSpecialisations() throws Exception {
		try (var in = getClass().getResourceAsStream("/data/villagers/villagers/specialisations/vanilla.json")) {
			Map<String, List<Specialisations.Option>> map = Specialisations.parse(JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject());
			for (String prof : List.of("farmer", "fisherman", "shepherd", "butcher", "leatherworker", "fletcher", "armorer",
					"weaponsmith", "toolsmith", "mason", "librarian", "cartographer", "cleric")) {
				assertTrue(map.containsKey("minecraft:" + prof), prof);
				assertTrue(map.get("minecraft:" + prof).size() >= 2, prof);
			}
		}
	}
}
