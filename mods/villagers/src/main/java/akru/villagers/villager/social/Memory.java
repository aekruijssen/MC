package akru.villagers.villager.social;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Something a villager remembers, with an emotional weight that fades over time. */
public final class Memory {
	public final MemoryType type;
	@Nullable
	public final UUID subject;
	public final String subjectName;
	public final CalendarInstant when;
	public final String text;
	public float weight;
	public int count = 1;

	public Memory(MemoryType type, @Nullable UUID subject, String subjectName, CalendarInstant when, float weight, String text) {
		this.type = type;
		this.subject = subject;
		this.subjectName = subjectName == null ? "" : subjectName;
		this.when = when;
		this.weight = weight;
		this.text = text;
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putString("type", type.name());
		if (subject != null) {
			t.putUuid("subject", subject);
		}
		t.putString("name", subjectName);
		t.put("when", VillagerProfile.instantToNbt(when));
		t.putFloat("w", weight);
		t.putInt("count", count);
		t.putString("text", text);
		return t;
	}

	@Nullable
	public static Memory fromNbt(NbtCompound t) {
		MemoryType type;
		try {
			type = MemoryType.valueOf(t.getString("type"));
		} catch (IllegalArgumentException e) {
			return null;
		}
		Memory m = new Memory(type, t.containsUuid("subject") ? t.getUuid("subject") : null, t.getString("name"),
				VillagerProfile.instantFromNbt(t.getCompound("when")), t.getFloat("w"), t.getString("text"));
		m.count = Math.max(1, t.getInt("count"));
		return m;
	}
}
