package akru.villagers.village;

import akru.villagers.core.calendar.CalendarInstant;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VillageTest {
	static Village sample(int id, BlockPos center) {
		Village v = new Village(id);
		v.name = "Oakbury";
		v.cultureId = new Identifier("villagers", "plains");
		v.dimension = "minecraft:overworld";
		v.center = center;
		v.bells.add(center);
		v.origin = VillageOrigin.VANILLA;
		v.structureId = "minecraft:village_plains";
		v.recordedOn = new CalendarInstant(0, 1, 30);
		v.members.add(UUID.randomUUID());
		v.addChronicle("10Sp1  Oakbury was first recorded.");
		return v;
	}

	@Test
	void roundTripsThroughNbt() {
		Village v = sample(4, new BlockPos(-407, 72, -747));
		Village w = Village.fromNbt(v.toNbt());
		assertEquals(4, w.id);
		assertEquals("Oakbury", w.name);
		assertEquals(v.cultureId, w.cultureId);
		assertEquals(v.dimension, w.dimension);
		assertEquals(v.center, w.center);
		assertEquals(v.bells, w.bells);
		assertEquals(VillageOrigin.VANILLA, w.origin);
		assertEquals("minecraft:village_plains", w.structureId);
		assertEquals(v.recordedOn, w.recordedOn);
		assertEquals(v.members, w.members);
		assertEquals(v.chronicle, w.chronicle);
	}

	@Test
	void playerBuiltHasNoStructure() {
		Village v = sample(1, BlockPos.ORIGIN);
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.structureId = null;
		Village w = Village.fromNbt(v.toNbt());
		assertEquals(VillageOrigin.PLAYER_BUILT, w.origin);
		assertNull(w.structureId);
	}

	@Test
	void isNearChecksDimensionAndRadius() {
		Village v = sample(1, new BlockPos(0, 64, 0));
		assertTrue(v.isNear("minecraft:overworld", new BlockPos(30, 64, 30), 64));
		assertFalse(v.isNear("minecraft:overworld", new BlockPos(100, 64, 0), 64));
		assertFalse(v.isNear("minecraft:the_nether", new BlockPos(0, 64, 0), 64));
	}

	@Test
	void chronicleIsCapped() {
		Village v = sample(1, BlockPos.ORIGIN);
		for (int i = 0; i < Village.MAX_CHRONICLE + 10; i++) {
			v.addChronicle("entry " + i);
		}
		assertEquals(Village.MAX_CHRONICLE, v.chronicle.size());
	}
}
