package akru.villagers.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CultureTest {
	static final String[] BUILT_IN = {"plains", "desert", "savanna", "taiga", "snow", "jungle", "swamp"};

	static Culture load(String name) throws Exception {
		String path = "/data/villagers/" + CultureRegistry.FOLDER + "/" + name + ".json";
		try (InputStream in = CultureTest.class.getResourceAsStream(path)) {
			assertNotNull(in, "missing " + path);
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			return Culture.fromJson(new Identifier("villagers", name), json);
		}
	}

	@Test
	void builtInCulturesAreComplete() throws Exception {
		for (String name : BUILT_IN) {
			Culture c = load(name);
			assertFalse(c.displayName().isBlank(), name);
			assertTrue(c.givenNames().size() >= 15, name + ": enough given names");
			assertTrue(c.familyNames().size() >= 8, name + ": enough family names");
			assertTrue(c.settlementRoots().size() >= 8, name + ": enough settlement roots");
			assertTrue(c.settlementSuffixes().size() >= 4, name + ": enough suffixes");
			assertFalse(c.villagerTypes().isEmpty(), name + ": maps to a villager type");
			assertEquals(c.givenNames().size(), new HashSet<>(c.givenNames()).size(), name + ": no duplicate given names");
		}
	}

	@Test
	void everyVanillaVillagerTypeHasExactlyOneCulture() throws Exception {
		Map<Identifier, String> owner = new HashMap<>();
		for (String name : BUILT_IN) {
			for (Identifier type : load(name).villagerTypes()) {
				assertNull(owner.put(type, name), type + " claimed twice");
			}
		}
		Set<String> vanilla = Set.of("plains", "desert", "savanna", "taiga", "snow", "jungle", "swamp");
		for (String t : vanilla) {
			assertTrue(owner.containsKey(new Identifier("minecraft", t)), "no culture for minecraft:" + t);
		}
	}

	@Test
	void culturesHaveTraitTendencies() throws Exception {
		for (String name : BUILT_IN) {
			assertFalse(load(name).traitBias().isEmpty(), name + " has trait_bias");
		}
		JsonObject json = JsonParser.parseString("{\"trait_bias\": {\"brave\": 2, \"not_a_trait\": 5}}").getAsJsonObject();
		Culture c = Culture.fromJson(new Identifier("test", "x"), json);
		assertEquals(Map.of(akru.villagers.villager.personality.Trait.BRAVE, 2.0), c.traitBias());
	}

	@Test
	void missingFieldsGiveEmptyLists() {
		Culture c = Culture.fromJson(new Identifier("test", "bare"), new JsonObject());
		assertEquals("bare", c.displayName());
		assertTrue(c.givenNames().isEmpty());
		assertTrue(c.villagerTypes().isEmpty());
		// and naming still works with empty lists
		assertNotNull(NameGenerator.settlementName(c.settlementRoots(), c.settlementSuffixes(), new java.util.Random(1), Set.of()));
	}
}
