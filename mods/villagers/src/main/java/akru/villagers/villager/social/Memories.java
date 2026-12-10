package akru.villagers.villager.social;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.personality.Trait;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A villager's memories. Feelings fade (half-life about two-thirds of a season); grudge-holders keep
 * bad memories, forgiving villagers let them go fast. Repeated small things (like trades with the
 * same player on the same day) strengthen one memory instead of piling up.
 */
public final class Memories {
	public static final int MAX = 50;
	/** Fraction of weight lost per season (exponential). */
	public static final double FADE_PER_SEASON = 1.0;
	public static final float FORGET_BELOW = 0.05f;

	private final List<Memory> list = new ArrayList<>();

	public List<Memory> all() {
		return list;
	}

	public void add(Memory m) {
		for (Memory existing : list) {
			if (existing.type == m.type && Objects.equals(existing.subject, m.subject)
					&& existing.when.seasonIndex() == m.when.seasonIndex() && existing.when.day() == m.when.day()) {
				existing.count++;
				existing.weight = clamp(existing.weight + m.weight * 0.5f);
				return;
			}
		}
		list.add(m);
		trim();
	}

	public void fade(double seasons, Set<Trait> traits) {
		for (Memory m : list) {
			double rate = FADE_PER_SEASON;
			if (m.weight < 0) {
				if (traits.contains(Trait.GRUDGE_HOLDER)) {
					rate = 0.1;
				} else if (traits.contains(Trait.FORGIVING)) {
					rate = 2.0;
				}
			}
			m.weight = (float) (m.weight * Math.exp(-rate * seasons));
		}
		list.removeIf(m -> Math.abs(m.weight) < FORGET_BELOW && !m.type.isLifeEvent());
	}

	/** Effect on mood in mood points, -30..30. */
	public float moodEffect() {
		float sum = 0;
		for (Memory m : list) {
			sum += m.weight;
		}
		return Math.max(-30f, Math.min(30f, sum * 15f));
	}

	public boolean has(MemoryType type) {
		return list.stream().anyMatch(m -> m.type == type);
	}

	/** Recently grieving: a strong death memory still weighs on them. */
	public boolean isGrieving() {
		return list.stream().anyMatch(m -> (m.type == MemoryType.RELATIVE_DIED || m.type == MemoryType.FRIEND_DIED) && m.weight <= -0.3f);
	}

	private void trim() {
		if (list.size() <= MAX) {
			return;
		}
		list.sort(Comparator.comparing((Memory m) -> m.type.isLifeEvent()).thenComparing(m -> Math.abs(m.weight)));
		while (list.size() > MAX) {
			list.remove(0);
		}
		list.sort(Comparator.comparing((Memory m) -> m.when.asSeasons()));
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		NbtList l = new NbtList();
		for (Memory m : list) {
			l.add(m.toNbt());
		}
		t.put("list", l);
		return t;
	}

	public static Memories fromNbt(NbtCompound t) {
		Memories mem = new Memories();
		for (NbtElement e : t.getList("list", NbtElement.COMPOUND_TYPE)) {
			Memory m = Memory.fromNbt((NbtCompound) e);
			if (m != null) {
				mem.list.add(m);
			}
		}
		return mem;
	}

	private static float clamp(float v) {
		return Math.max(-1f, Math.min(1f, v));
	}

	public static Memory of(MemoryType type, java.util.UUID subject, String name, CalendarInstant when, String text) {
		return new Memory(type, subject, name, when, type.defaultWeight(), text);
	}
}
