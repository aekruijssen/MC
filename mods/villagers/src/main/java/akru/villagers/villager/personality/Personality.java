package akru.villagers.villager.personality;

import net.minecraft.nbt.NbtCompound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A villager's position on each {@link Axis}, each -1..1. */
public final class Personality {
	private final float[] values = new float[Axis.values().length];

	public float get(Axis axis) {
		return values[axis.ordinal()];
	}

	public Personality set(Axis axis, float value) {
		values[axis.ordinal()] = clamp(value);
		return this;
	}

	/** Random personality, roughly bell-shaped around neutral. */
	public static Personality random(Random random) {
		Personality p = new Personality();
		for (Axis a : Axis.values()) {
			p.set(a, (float) (random.nextGaussian() * 0.45));
		}
		return p;
	}

	/** Children lean toward the average of their parents, with their own variation. */
	public static Personality inherit(Personality a, Personality b, Random random) {
		Personality p = new Personality();
		for (Axis axis : Axis.values()) {
			float parents = b == null ? a.get(axis) : (a.get(axis) + b.get(axis)) / 2f;
			p.set(axis, (float) (parents * 0.6 + random.nextGaussian() * 0.35));
		}
		return p;
	}

	/** Notable sides of this personality, strongest first. */
	public List<String> describe() {
		List<Axis> axes = new ArrayList<>(List.of(Axis.values()));
		axes.sort((x, y) -> Float.compare(Math.abs(get(y)), Math.abs(get(x))));
		List<String> out = new ArrayList<>();
		for (Axis a : axes) {
			String d = a.describe(get(a));
			if (d != null) {
				out.add(d);
			}
		}
		return out;
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		for (Axis a : Axis.values()) {
			t.putFloat(a.name(), get(a));
		}
		return t;
	}

	public static Personality fromNbt(NbtCompound t) {
		Personality p = new Personality();
		for (Axis a : Axis.values()) {
			p.set(a, t.getFloat(a.name()));
		}
		return p;
	}

	private static float clamp(float v) {
		return Math.max(-1f, Math.min(1f, v));
	}
}
