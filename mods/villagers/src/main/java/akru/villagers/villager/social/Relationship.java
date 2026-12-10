package akru.villagers.villager.social;

import net.minecraft.nbt.NbtCompound;

import java.util.EnumSet;

/**
 * How one villager feels about someone (another villager, by profile id, or a player, by player id).
 * affinity -100..100, trust 0..100, familiarity 0..100.
 */
public final class Relationship {
	public static final float FRIEND = 40f;
	public static final float RIVAL = -40f;

	public float affinity;
	public float trust = 30f;
	public float familiarity;
	public String name = "";
	public final EnumSet<RelationTag> tags = EnumSet.noneOf(RelationTag.class);
	/** Day (world day number) of the last gift from them, -1 = never. Repeated gifts the same day count less. */
	public long lastGiftDay = -1;

	public boolean isFriend() {
		return affinity >= FRIEND;
	}

	public boolean isRival() {
		return affinity <= RIVAL;
	}

	public boolean isFamily() {
		return tags.stream().anyMatch(RelationTag::isFamily);
	}

	public boolean isPlayer() {
		return tags.contains(RelationTag.PLAYER);
	}

	/** Whether to keep this one when trimming the list. */
	public boolean isPermanent() {
		return isFamily() || tags.contains(RelationTag.MENTOR) || tags.contains(RelationTag.APPRENTICE) || tags.contains(RelationTag.WRONGED_BY);
	}

	public String label() {
		StringBuilder sb = new StringBuilder();
		for (RelationTag t : tags) {
			if (t != RelationTag.PLAYER) {
				sb.append(sb.isEmpty() ? "" : ", ").append(t.displayName());
			}
		}
		String feeling = isFriend() ? "Friend" : isRival() ? "Rival" : familiarity < 15 ? "Stranger" : "Acquaintance";
		if (sb.isEmpty()) {
			return feeling;
		}
		return sb + (isFriend() || isRival() ? ", " + feeling.toLowerCase() : "");
	}

	public void addAffinity(float d) {
		affinity = Math.max(-100f, Math.min(100f, affinity + d));
	}

	public void addTrust(float d) {
		trust = Math.max(0f, Math.min(100f, trust + d));
	}

	public void addFamiliarity(float d) {
		familiarity = Math.max(0f, Math.min(100f, familiarity + d));
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putFloat("a", affinity);
		t.putFloat("t", trust);
		t.putFloat("f", familiarity);
		t.putString("n", name);
		int bits = 0;
		for (RelationTag tag : tags) {
			bits |= 1 << tag.ordinal();
		}
		t.putInt("tags", bits);
		if (lastGiftDay >= 0) {
			t.putLong("gift", lastGiftDay);
		}
		return t;
	}

	public static Relationship fromNbt(NbtCompound t) {
		Relationship r = new Relationship();
		r.affinity = t.getFloat("a");
		r.trust = t.getFloat("t");
		r.familiarity = t.getFloat("f");
		r.name = t.getString("n");
		r.lastGiftDay = t.contains("gift") ? t.getLong("gift") : -1;
		int bits = t.getInt("tags");
		for (RelationTag tag : RelationTag.values()) {
			if ((bits & (1 << tag.ordinal())) != 0) {
				r.tags.add(tag);
			}
		}
		return r;
	}
}
