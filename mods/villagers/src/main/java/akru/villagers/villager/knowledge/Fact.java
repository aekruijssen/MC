package akru.villagers.villager.knowledge;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * One thing a villager knows. {@code key} identifies the fact (two villagers knowing the same key
 * know the same thing). Rumours about a player carry {@code subject} (the player) and a
 * {@code sentiment} (-1 bad news about them .. +1 good news), which colours what listeners think.
 */
public record Fact(FactKind kind, String key, String text, CalendarInstant learned, @Nullable String heardFrom,
		@Nullable UUID subject, String subjectName, float sentiment) {

	public boolean firsthand() {
		return heardFrom == null;
	}

	/** The same fact as heard from {@code teller}. */
	public Fact retold(String teller, CalendarInstant now) {
		return new Fact(kind, key, text, now, teller, subject, subjectName, sentiment);
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putString("kind", kind.name());
		t.putString("key", key);
		t.putString("text", text);
		t.put("when", VillagerProfile.instantToNbt(learned));
		if (heardFrom != null) {
			t.putString("from", heardFrom);
		}
		if (subject != null) {
			t.putUuid("subject", subject);
			t.putString("subjectName", subjectName);
		}
		if (sentiment != 0f) {
			t.putFloat("sentiment", sentiment);
		}
		return t;
	}

	@Nullable
	public static Fact fromNbt(NbtCompound t) {
		try {
			return new Fact(FactKind.valueOf(t.getString("kind")), t.getString("key"), t.getString("text"),
					VillagerProfile.instantFromNbt(t.getCompound("when")), t.contains("from") ? t.getString("from") : null,
					t.containsUuid("subject") ? t.getUuid("subject") : null, t.getString("subjectName"), t.getFloat("sentiment"));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
