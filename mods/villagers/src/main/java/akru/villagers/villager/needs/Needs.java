package akru.villagers.villager.needs;

import net.minecraft.nbt.NbtCompound;

/** Current need levels, each 0..100. New villagers start fairly content. */
public final class Needs {
	public static final float START = 75f;
	private final float[] values = new float[Need.values().length];

	public Needs() {
		java.util.Arrays.fill(values, START);
	}

	public float get(Need n) {
		return values[n.ordinal()];
	}

	public void set(Need n, float v) {
		values[n.ordinal()] = Math.max(0f, Math.min(100f, v));
	}

	public void add(Need n, float delta) {
		set(n, get(n) + delta);
	}

	/** Move toward {@code target} by at most {@code maxStep}. */
	public void approach(Need n, float target, float maxStep) {
		float v = get(n);
		float t = Math.max(0f, Math.min(100f, target));
		if (v < t) {
			set(n, Math.min(t, v + maxStep));
		} else {
			set(n, Math.max(t, v - maxStep));
		}
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		for (Need n : Need.values()) {
			t.putFloat(n.name(), get(n));
		}
		return t;
	}

	public static Needs fromNbt(NbtCompound t) {
		Needs needs = new Needs();
		for (Need n : Need.values()) {
			if (t.contains(n.name())) {
				needs.set(n, t.getFloat(n.name()));
			}
		}
		return needs;
	}
}
