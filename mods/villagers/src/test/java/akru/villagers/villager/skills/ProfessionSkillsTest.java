package akru.villagers.villager.skills;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class ProfessionSkillsTest {
	@Test
	void vanillaProfessionsAllMapToASkill() throws Exception {
		try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/data/villagers/villagers/professions/vanilla.json"))) {
			Map<String, Skill> map = ProfessionSkills.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			assertEquals(13, map.size(), "all 13 vanilla professions");
			assertEquals(Skill.FARMING, map.get("minecraft:farmer"));
			assertEquals(Skill.SMITHING, map.get("minecraft:armorer"));
			ProfessionSkills.putAll(map);
		}
	}

	@Test
	void jobless() {
		assertNull(ProfessionSkills.forProfession("minecraft:none"));
		assertNull(ProfessionSkills.forProfession("minecraft:nitwit"));
		assertEquals(Skill.CRAFTING, ProfessionSkills.forProfession("somemod:tea_maker"));
	}
}
