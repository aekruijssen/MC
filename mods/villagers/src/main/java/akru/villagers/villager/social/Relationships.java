package akru.villagers.villager.social;

import akru.villagers.villager.personality.Trait;
import net.minecraft.nbt.NbtCompound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everyone a villager has feelings about, kept to a manageable size. */
public final class Relationships {
	private final Map<UUID, Relationship> byId = new LinkedHashMap<>();

	public Relationship get(UUID id) {
		return byId.get(id);
	}

	public Relationship getOrCreate(UUID id, String name) {
		Relationship r = byId.computeIfAbsent(id, k -> new Relationship());
		if (name != null && !name.isBlank()) {
			r.name = name;
		}
		return r;
	}

	public Map<UUID, Relationship> all() {
		return byId;
	}

	public int size() {
		return byId.size();
	}

	public long friendCount() {
		return byId.values().stream().filter(r -> !r.isPlayer() && r.isFriend()).count();
	}

	/**
	 * Feelings fade without contact. Familiarity drops; affinity drifts toward 0. Grudge-holders keep
	 * negative feelings; forgiving villagers drop them fast. Family bonds don't fade below fond.
	 */
	public void decay(double seasons, Set<Trait> traits) {
		float s = (float) seasons;
		for (Relationship r : byId.values()) {
			r.addFamiliarity(-4f * s);
			float rate = 5f * s;
			if (r.affinity < 0) {
				if (traits.contains(Trait.GRUDGE_HOLDER)) {
					rate = 0f;
				} else if (traits.contains(Trait.FORGIVING)) {
					rate *= 3f;
				}
				r.affinity = Math.min(0f, r.affinity + rate);
			} else {
				float floor = r.isFamily() ? 30f : 0f;
				r.affinity = Math.max(Math.min(r.affinity, floor), r.affinity - rate);
			}
		}
	}

	/** Keep family/mentors, then the strongest feelings, up to {@code max}. */
	public void trim(int max) {
		if (byId.size() <= max) {
			return;
		}
		List<Map.Entry<UUID, Relationship>> entries = new ArrayList<>(byId.entrySet());
		entries.sort(Comparator.comparing((Map.Entry<UUID, Relationship> e) -> !e.getValue().isPermanent())
				.thenComparing(e -> -(Math.abs(e.getValue().affinity) + e.getValue().familiarity)));
		byId.clear();
		for (int i = 0; i < entries.size() && i < Math.max(max, countPermanent(entries)); i++) {
			byId.put(entries.get(i).getKey(), entries.get(i).getValue());
		}
	}

	private static int countPermanent(List<Map.Entry<UUID, Relationship>> entries) {
		return (int) entries.stream().filter(e -> e.getValue().isPermanent()).count();
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		for (Map.Entry<UUID, Relationship> e : byId.entrySet()) {
			t.put(e.getKey().toString(), e.getValue().toNbt());
		}
		return t;
	}

	public static Relationships fromNbt(NbtCompound t) {
		Relationships r = new Relationships();
		for (String key : t.getKeys()) {
			try {
				r.byId.put(UUID.fromString(key), Relationship.fromNbt(t.getCompound(key)));
			} catch (IllegalArgumentException ignored) {
				// skip malformed keys
			}
		}
		return r;
	}
}
