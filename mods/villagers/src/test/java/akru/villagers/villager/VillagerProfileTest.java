package akru.villagers.villager;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VillagerProfileTest {
	static VillagerProfile sample() {
		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), UUID.randomUUID());
		p.givenName = "Alden";
		p.familyName = "Oakes";
		p.birth = new CalendarInstant(-6, 12, 30);
		p.bornObserved = true;
		p.parents.add(UUID.randomUUID());
		p.parents.add(UUID.randomUUID());
		p.cultureId = new Identifier("villagers", "plains");
		p.birthVillageId = 2;
		p.villageId = 3;
		p.profession = "minecraft:farmer";
		p.villagerType = "minecraft:plains";
		p.dimension = "minecraft:overworld";
		p.lastKnownPos = new BlockPos(10, 64, -20);
		p.addHistory("10Sp1  Alden Oakes was born.");
		return p;
	}

	@Test
	void roundTripsThroughNbt() {
		VillagerProfile p = sample();
		p.nickname = "Al";
		p.lastNameplate = "Al";
		p.status = ProfileStatus.DEAD;
		p.death = new CalendarInstant(3, 4, 30);
		p.deathCause = "Alden Oakes was slain by Zombie";

		VillagerProfile q = VillagerProfile.fromNbt(p.toNbt());
		assertEquals(p.profileId, q.profileId);
		assertEquals(p.entityUuid, q.entityUuid);
		assertEquals("Alden", q.givenName);
		assertEquals("Oakes", q.familyName);
		assertEquals("Al", q.nickname);
		assertEquals("Al", q.lastNameplate);
		assertEquals(p.birth, q.birth);
		assertTrue(q.bornObserved);
		assertEquals(p.parents, q.parents);
		assertEquals(p.cultureId, q.cultureId);
		assertEquals(2, q.birthVillageId);
		assertEquals(3, q.villageId);
		assertEquals(ProfileStatus.DEAD, q.status);
		assertEquals(p.death, q.death);
		assertEquals(p.deathCause, q.deathCause);
		assertEquals("minecraft:farmer", q.profession);
		assertEquals(p.lastKnownPos, q.lastKnownPos);
		assertEquals(p.history, q.history);
	}

	@Test
	void mindRoundTripsThroughNbt() {
		VillagerProfile p = sample();
		java.util.Random r = new java.util.Random(3);
		p.personality = akru.villagers.villager.personality.Personality.random(r);
		p.traits.add(akru.villagers.villager.personality.Trait.BRAVE);
		p.traits.add(akru.villagers.villager.personality.Trait.GREEN_THUMB);
		p.needs.set(akru.villagers.villager.needs.Need.HUNGER, 12);
		p.skills.set(akru.villagers.villager.skills.Skill.FARMING, 44);
		UUID friend = UUID.randomUUID();
		p.relationships.getOrCreate(friend, "Vera").affinity = 50;
		p.memories.add(akru.villagers.villager.social.Memories.of(akru.villagers.villager.social.MemoryType.NEW_FRIEND, friend, "Vera", p.birth, "Became friends with Vera"));
		p.goals.active().add(akru.villagers.villager.goals.LifeGoal.EXPLORE);
		p.ateFood("minecraft:bread");
		p.playerTrades = 7;
		p.visited(123L);
		p.lastSimTick = 5000;
		p.lastSlowUpdate = new CalendarInstant(2, 3, 30);
		p.homeQuality = 64;
		p.specialisation = "Vintner";
		p.knowledge.learn(akru.villagers.villager.knowledge.Rumours.place("place:village:1", "Home: Oakbury", p.birth));
		p.goals.request = new akru.villagers.villager.goals.Request(akru.villagers.villager.goals.LifeGoal.EXPLORE, "minecraft:map", 1, "to explore", 2, p.birth, null);

		VillagerProfile q = VillagerProfile.fromNbt(p.toNbt());
		assertEquals("Vintner", q.specialisation);
		assertTrue(q.knowledge.knows("place:village:1"));
		assertEquals("minecraft:map", q.goals.request.itemId);
		assertTrue(q.hasMind());
		assertEquals(p.traits, q.traits);
		assertEquals(12, q.needs.get(akru.villagers.villager.needs.Need.HUNGER), 1e-6);
		assertEquals(44, q.skills.get(akru.villagers.villager.skills.Skill.FARMING), 1e-6);
		assertEquals(50, q.relationships.get(friend).affinity, 1e-6);
		assertEquals(1, q.memories.all().size());
		assertEquals(p.goals.active(), q.goals.active());
		assertEquals(List.of("minecraft:bread"), q.recentFoods);
		assertEquals(7, q.playerTrades);
		assertTrue(q.placesVisited.contains(123L));
		assertEquals(5000, q.lastSimTick);
		assertEquals(p.lastSlowUpdate, q.lastSlowUpdate);
		assertEquals(64, q.homeQuality, 1e-6);
	}

	@Test
	void phase0ProfilesLoadWithoutAMind() {
		VillagerProfile q = VillagerProfile.fromNbt(sample().toNbt());
		assertFalse(q.hasMind(), "gets a mind generated in game");
		assertEquals(-1, q.lastSimTick);
	}

	@Test
	void dietVariety() {
		VillagerProfile p = sample();
		assertEquals(0, p.dietVariety());
		for (int i = 0; i < 10; i++) {
			p.ateFood("minecraft:bread");
		}
		assertEquals(VillagerProfile.MAX_RECENT_FOODS, p.recentFoods.size());
		assertEquals(0.25f, p.dietVariety(), 1e-6);
		p.ateFood("minecraft:carrot");
		p.ateFood("minecraft:potato");
		p.ateFood("minecraft:beetroot");
		assertEquals(1f, p.dietVariety(), 1e-6);
	}

	@Test
	void optionalFieldsStayEmpty() {
		VillagerProfile q = VillagerProfile.fromNbt(sample().toNbt());
		assertNull(q.nickname);
		assertNull(q.death);
		assertNull(q.deathCause);
		assertEquals(ProfileStatus.ALIVE, q.status);
	}

	@Test
	void namesAndDisplayName() {
		VillagerProfile p = sample();
		assertEquals("Alden Oakes", p.fullName());
		assertEquals("Alden Oakes", p.displayName());
		p.nickname = "Al";
		assertEquals("Al", p.displayName());
		p.familyName = "";
		assertEquals("Alden", p.fullName());
	}

	@Test
	void lifeStageUsesDeathDateForTheDead() {
		VillagerProfile p = sample();
		p.birth = new CalendarInstant(0, 1, 30);
		CalendarInstant muchLater = new CalendarInstant(100, 1, 30);
		assertTrue(p.lifeStage(muchLater).pastLifespan());

		p.status = ProfileStatus.DEAD;
		p.death = new CalendarInstant(5, 1, 30); // died as a Teenager
		assertEquals(LifeStage.TEENAGER, p.lifeStage(muchLater).stage());
	}

	@Test
	void historyIsCapped() {
		VillagerProfile p = sample();
		for (int i = 0; i < VillagerProfile.MAX_HISTORY + 50; i++) {
			p.addHistory("line " + i);
		}
		assertEquals(VillagerProfile.MAX_HISTORY, p.history.size());
		assertEquals("line " + (VillagerProfile.MAX_HISTORY + 49), p.history.get(p.history.size() - 1));
	}
}
