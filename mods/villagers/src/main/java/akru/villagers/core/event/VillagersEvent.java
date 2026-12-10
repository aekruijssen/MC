package akru.villagers.core.event;

import akru.villagers.core.calendar.CalendarInstant;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Something notable that happened: who, where, when. Events feed villager life histories, village
 * chronicles, the world log, and later memories and rumours.
 *
 * @param subjects villager profile ids involved (may be empty)
 * @param villageId village involved, or -1
 * @param text      human-readable description
 */
public record VillagersEvent(VillagersEventType type, CalendarInstant when, List<UUID> subjects, int villageId, String text) {

	public NbtCompound toNbt() {
		NbtCompound tag = new NbtCompound();
		tag.putString("type", type.name());
		tag.putLong("season", when.seasonIndex());
		tag.putInt("day", when.day());
		tag.putInt("len", when.seasonLength());
		NbtList subs = new NbtList();
		for (UUID id : subjects) {
			subs.add(NbtHelper.fromUuid(id));
		}
		tag.put("subjects", subs);
		tag.putInt("village", villageId);
		tag.putString("text", text);
		return tag;
	}

	public static VillagersEvent fromNbt(NbtCompound tag) {
		VillagersEventType type;
		try {
			type = VillagersEventType.valueOf(tag.getString("type"));
		} catch (IllegalArgumentException e) {
			return null; // unknown type from a newer/older version: drop it
		}
		List<UUID> subjects = new ArrayList<>();
		for (NbtElement e : tag.getList("subjects", NbtElement.INT_ARRAY_TYPE)) {
			subjects.add(NbtHelper.toUuid(e));
		}
		CalendarInstant when = new CalendarInstant(tag.getLong("season"), tag.getInt("day"), Math.max(1, tag.getInt("len")));
		return new VillagersEvent(type, when, subjects, tag.getInt("village"), tag.getString("text"));
	}
}
