package akru.villagers.villager.skills;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import net.minecraft.nbt.NbtCompound;

import java.util.Random;
import java.util.Set;

/**
 * Skill levels 0..100. Practice raises a skill with diminishing returns; unused skills slowly fade.
 */
public final class Skills {
	/** Skill gained per hour of practice at level 0 (before multipliers). */
	public static final float GAIN_PER_HOUR = 0.6f;
	/** Skill lost per season when not practised (never below {@link #FLOOR_FRACTION} of the peak). */
	public static final float DECAY_PER_SEASON = 1.5f;
	public static final float FLOOR_FRACTION = 0.6f;
	/** Learning bonus while a master of the same skill is mentoring. */
	public static final float MENTOR_BONUS = 1.5f;

	private final float[] levels = new float[Skill.values().length];
	private final float[] peaks = new float[Skill.values().length];

	public float get(Skill s) {
		return levels[s.ordinal()];
	}

	public void set(Skill s, float v) {
		levels[s.ordinal()] = clamp(v);
		peaks[s.ordinal()] = Math.max(peaks[s.ordinal()], levels[s.ordinal()]);
	}

	/** Practise for some hours. Returns the amount gained. */
	public float practice(Skill s, double hours, float multiplier) {
		float before = get(s);
		float gain = (float) (GAIN_PER_HOUR * hours * multiplier * (1f - before / 110f));
		set(s, before + Math.max(0, gain));
		return get(s) - before;
	}

	/** Learning speed multiplier from age, traits, personality and mentoring. */
	public static float learningMultiplier(Skill s, LifeStage stage, Set<Trait> traits, Personality p, boolean mentored) {
		float m = 1f + 0.3f * p.get(Axis.DILIGENCE);
		if (stage == LifeStage.TEENAGER || stage == LifeStage.YOUNG_ADULT) {
			m *= 1.3f;
		} else if (stage == LifeStage.ELDER) {
			m *= 0.7f;
		}
		if (s == Skill.FARMING && traits.contains(Trait.GREEN_THUMB)) {
			m *= 1.6f;
		}
		if (s == Skill.TRADING && traits.contains(Trait.GREEDY)) {
			m *= 1.3f;
		}
		if (traits.contains(Trait.AMBITIOUS)) {
			m *= 1.15f;
		}
		if (mentored) {
			m *= MENTOR_BONUS;
		}
		return Math.max(0.1f, m);
	}

	/** Fade skills not in {@code practised} over elapsed seasons. */
	public void decay(double seasons, Set<Skill> practised) {
		for (Skill s : Skill.values()) {
			if (practised.contains(s)) {
				continue;
			}
			float floor = peaks[s.ordinal()] * FLOOR_FRACTION;
			levels[s.ordinal()] = Math.max(floor, levels[s.ordinal()] - (float) (DECAY_PER_SEASON * seasons));
		}
	}

	/** Starting skills for a villager that already existed: older and higher-level villagers know more. */
	public static Skills initial(Skill primary, LifeStage stage, int vanillaLevel, Random random) {
		Skills skills = new Skills();
		for (Skill s : Skill.values()) {
			skills.set(s, random.nextFloat() * (stage.isAdult() ? 12f : 4f));
		}
		if (primary != null && stage.ordinal() >= LifeStage.TEENAGER.ordinal()) {
			float stageBonus = switch (stage) {
				case TEENAGER -> 0f;
				case YOUNG_ADULT -> 8f;
				case ADULT -> 18f;
				case ELDER -> 25f;
				default -> 0f;
			};
			skills.set(primary, 10f + Math.max(0, vanillaLevel - 1) * 11f + stageBonus + random.nextFloat() * 12f);
		}
		skills.set(Skill.TRADING, Math.max(skills.get(Skill.TRADING), Math.max(0, vanillaLevel - 1) * 8f));
		return skills;
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		for (Skill s : Skill.values()) {
			NbtCompound e = new NbtCompound();
			e.putFloat("v", levels[s.ordinal()]);
			e.putFloat("p", peaks[s.ordinal()]);
			t.put(s.name(), e);
		}
		return t;
	}

	public static Skills fromNbt(NbtCompound t) {
		Skills skills = new Skills();
		for (Skill s : Skill.values()) {
			NbtCompound e = t.getCompound(s.name());
			skills.levels[s.ordinal()] = clamp(e.getFloat("v"));
			skills.peaks[s.ordinal()] = clamp(e.getFloat("p"));
		}
		return skills;
	}

	private static float clamp(float v) {
		return Math.max(0f, Math.min(100f, v));
	}
}
