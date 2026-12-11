package akru.villagers.command;

import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.skills.Skill;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VillagerEditsTest {
	static VillagerProfile maren() {
		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), UUID.randomUUID());
		p.givenName = "Maren";
		p.familyName = "Netley";
		p.personality = new Personality();
		return p;
	}

	@Test
	void needsSkillsAndPersonalityAreSetWithinRange() {
		VillagerProfile p = maren();
		VillagerEdits.need(p, Need.HUNGER, 10);
		assertEquals(10, p.needs.get(Need.HUNGER), 1e-6);
		VillagerEdits.need(p, Need.HUNGER, 500);
		assertEquals(100, p.needs.get(Need.HUNGER), 1e-6);
		VillagerEdits.skill(p, Skill.FISHING, 80);
		assertEquals(80, p.skills.get(Skill.FISHING), 1e-6);
		String line = VillagerEdits.personality(p, Axis.BOLDNESS, 90);
		assertEquals(0.9f, p.personality.get(Axis.BOLDNESS), 1e-6);
		assertTrue(line.toLowerCase().contains("bold"), line);
		assertTrue(VillagerEdits.personality(p, Axis.BOLDNESS, 0).contains("middling"));
	}

	@Test
	void namesTakeAGivenAndOptionallyAFamilyName() {
		VillagerProfile p = maren();
		VillagerEdits.name(p, "Odile");
		assertEquals("Odile Netley", p.displayName());
		VillagerEdits.name(p, "Odile  van Brine");
		assertEquals("Odile van Brine", p.displayName());
		assertThrows(IllegalArgumentException.class, () -> VillagerEdits.name(p, "   "));
	}

	@Test
	void showListsWhatCanBeEdited() {
		VillagerProfile p = maren();
		p.skills.set(Skill.FISHING, 40);
		var lines = VillagerEdits.show(p);
		assertTrue(lines.get(0).startsWith("Maren Netley"));
		assertTrue(lines.stream().anyMatch(l -> l.contains("Fishing 40")));
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("Personality")));
	}
}
