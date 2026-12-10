package akru.villagers.core;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.event.VillagersEvent;
import akru.villagers.core.event.VillagersEventType;
import net.minecraft.nbt.NbtCompound;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VillagersEventTest {
	@Test
	void roundTripsThroughNbt() {
		VillagersEvent e = new VillagersEvent(VillagersEventType.VILLAGER_BORN, new CalendarInstant(7, 12, 30),
				List.of(UUID.randomUUID(), UUID.randomUUID()), 3, "Ivy was born.");
		assertEquals(e, VillagersEvent.fromNbt(e.toNbt()));
	}

	@Test
	void unknownTypesAreDropped() {
		NbtCompound tag = new VillagersEvent(VillagersEventType.VILLAGER_BORN, new CalendarInstant(0, 1, 30), List.of(), -1, "x").toNbt();
		tag.putString("type", "SOMETHING_FROM_THE_FUTURE");
		assertNull(VillagersEvent.fromNbt(tag));
	}

	@Test
	void onlyNotableEventsGoInChronicles() {
		assertTrue(VillagersEventType.VILLAGER_BORN.isChronicleWorthy());
		assertTrue(VillagersEventType.VILLAGER_DIED.isChronicleWorthy());
		assertTrue(VillagersEventType.VILLAGE_RECORDED.isChronicleWorthy());
		assertFalse(VillagersEventType.VILLAGER_RECORDED.isChronicleWorthy());
		assertFalse(VillagersEventType.SEASON_CHANGED.isChronicleWorthy());
	}
}
