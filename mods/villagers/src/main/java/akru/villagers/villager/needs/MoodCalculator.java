package akru.villagers.villager.needs;

import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;

import java.util.ArrayList;
import java.util.List;

/**
 * Mood = weighted average of needs, minus a penalty for desperate needs, plus the emotional weight
 * of recent memories. Volatile villagers swing further from neutral; calm ones less.
 */
public final class MoodCalculator {
	/** Needs below this count as desperate. */
	public static final float CRITICAL = 20f;
	/** How hard a desperate need drags mood down. */
	public static final float PENALTY_FACTOR = 6f;

	private MoodCalculator() {
	}

	/** @param reasons explanations shown in the UI, most important first */
	public record Result(float score, Mood mood, List<String> reasons) {
	}

	public static Result calculate(Needs needs, float[] weights, float memoryEffect, Personality personality) {
		float sum = 0;
		float total = 0;
		float penalty = 0;
		List<Need> worst = new ArrayList<>();
		for (Need n : Need.values()) {
			float w = weights[n.ordinal()];
			if (w <= 0) {
				continue;
			}
			float v = needs.get(n);
			sum += v * w;
			total += w;
			if (v < CRITICAL) {
				penalty += (CRITICAL - v) * w;
				worst.add(n);
			}
		}
		float base = total > 0 ? sum / total : 50f;
		float score = base - (total > 0 ? penalty / total * PENALTY_FACTOR : 0) + memoryEffect;
		float swing = 1f - 0.3f * personality.get(Axis.TEMPER); // volatile (negative temper) swings more
		score = 50f + (score - 50f) * swing;
		score = Math.max(0f, Math.min(100f, score));

		List<String> reasons = new ArrayList<>();
		worst.sort((a, b) -> Float.compare(needs.get(a), needs.get(b)));
		for (Need n : worst) {
			reasons.add("Desperate for " + n.displayName().toLowerCase() + " (" + Math.round(needs.get(n)) + ")");
		}
		if (memoryEffect <= -5) {
			reasons.add("Troubled by recent memories");
		} else if (memoryEffect >= 5) {
			reasons.add("Cheered by recent memories");
		}
		Need low = null;
		Need high = null;
		for (Need n : Need.values()) {
			if (weights[n.ordinal()] <= 0) {
				continue;
			}
			if (low == null || needs.get(n) < needs.get(low)) {
				low = n;
			}
			if (high == null || needs.get(n) > needs.get(high)) {
				high = n;
			}
		}
		if (low != null && !worst.contains(low) && needs.get(low) < 50) {
			reasons.add("Wants more " + low.displayName().toLowerCase() + " (" + Math.round(needs.get(low)) + ")");
		}
		if (high != null && needs.get(high) >= 80) {
			reasons.add("Good " + high.displayName().toLowerCase() + " (" + Math.round(needs.get(high)) + ")");
		}
		return new Result(score, Mood.ofScore(score), reasons);
	}
}
