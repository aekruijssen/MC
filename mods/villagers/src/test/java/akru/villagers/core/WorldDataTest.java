package akru.villagers.core;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.event.VillagersEvent;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.village.Village;
import akru.villagers.village.VillageOrigin;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WorldDataTest {
	private final int originalMaxEvents = VillagersConfig.get().maxWorldEvents;

	@AfterEach
	void restoreConfig() {
		VillagersConfig.get().maxWorldEvents = originalMaxEvents;
	}

	private static VillagerProfile profile() {
		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), UUID.randomUUID());
		p.givenName = "Vera";
		p.familyName = "Cobble";
		p.birth = new CalendarInstant(-3, 5, 30);
		p.cultureId = new Identifier("villagers", "plains");
		return p;
	}

	private static Village village(WorldData data) {
		Village v = data.newVillage();
		v.name = "Thistledale";
		v.cultureId = new Identifier("villagers", "plains");
		v.dimension = "minecraft:overworld";
		v.center = new BlockPos(1, 2, 3);
		v.origin = VillageOrigin.VANILLA;
		v.recordedOn = new CalendarInstant(0, 1, 30);
		return v;
	}

	@Test
	void savesAndLoadsEverything() {
		WorldData data = new WorldData();
		data.calendar.advanceDays(45, 30, null);
		VillagerProfile p = profile();
		data.putProfile(p);
		Village v = village(data);
		v.members.add(p.profileId);
		data.recordEvent(new VillagersEvent(VillagersEventType.VILLAGE_RECORDED, data.calendar.now(), List.of(), v.id, "recorded"));

		NbtCompound nbt = data.writeNbt(new NbtCompound());
		assertEquals(WorldData.DATA_VERSION, nbt.getInt("dataVersion"));

		WorldData loaded = WorldData.fromNbt(nbt);
		assertEquals(data.calendar.now(), loaded.calendar.now());
		assertNotNull(loaded.profile(p.profileId));
		assertSame(loaded.profile(p.profileId), loaded.profileByEntity(p.entityUuid));
		assertEquals("Thistledale", loaded.village(v.id).name);
		assertEquals(1, loaded.events().size());

		// new village ids continue after the loaded ones
		assertTrue(loaded.newVillage().id > v.id);
	}

	@Test
	void rekeyingFollowsTheNewEntity() {
		WorldData data = new WorldData();
		VillagerProfile p = profile();
		UUID oldEntity = p.entityUuid;
		data.putProfile(p);
		UUID zombie = UUID.randomUUID();
		data.rekeyProfile(p, zombie);
		assertNull(data.profileByEntity(oldEntity));
		assertSame(p, data.profileByEntity(zombie));
		assertSame(p, data.profile(p.profileId));
	}

	@Test
	void eventLogIsCapped() {
		VillagersConfig.get().maxWorldEvents = 100;
		WorldData data = new WorldData();
		for (int i = 0; i < 150; i++) {
			data.recordEvent(new VillagersEvent(VillagersEventType.SEASON_CHANGED, data.calendar.now(), List.of(), -1, "e" + i));
		}
		assertEquals(100, data.events().size());
		assertEquals("e50", data.events().iterator().next().text());
	}

	@Test
	void emptyNbtGivesFreshData() {
		WorldData loaded = WorldData.fromNbt(new NbtCompound());
		assertTrue(loaded.profiles().isEmpty());
		assertTrue(loaded.villages().isEmpty());
		assertEquals(1, loaded.newVillage().id);
	}
}
