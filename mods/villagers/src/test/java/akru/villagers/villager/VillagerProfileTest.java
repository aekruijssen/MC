package akru.villagers.villager;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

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
