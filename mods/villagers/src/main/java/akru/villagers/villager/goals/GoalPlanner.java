package akru.villagers.villager.goals;

import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** Picks which life goal a villager works on right now, and how much they care. */
public final class GoalPlanner {
	private GoalPlanner() {
	}

	/** How strongly a villager wants to work on {@code goal} (0..1). Unfinished goals pull harder. */
	public static float urgency(LifeGoal goal, float progress, Set<Trait> traits, Personality p) {
		float u = 0.4f + 0.6f * (1f - Math.max(0f, Math.min(1f, progress)));
		u *= 1f + 0.25f * p.get(Axis.DILIGENCE);
		if (traits.contains(Trait.AMBITIOUS)) {
			u *= 1.2f;
		}
		switch (goal) {
			case SEEK_JUSTICE -> u *= traits.contains(Trait.GRUDGE_HOLDER) ? 1.4f : traits.contains(Trait.FORGIVING) ? 0.6f : 1f;
			case START_FAMILY -> u *= traits.contains(Trait.ROMANTIC) ? 1.3f : 1f;
			case EXPLORE -> u *= 1f + 0.3f * p.get(Axis.CURIOSITY);
			default -> {
			}
		}
		return Math.max(0f, Math.min(1f, u));
	}

	/** The active goal with the highest urgency (justice first), or null if there are none. */
	@Nullable
	public static LifeGoal focus(Goals goals, GoalProgressInputs in, Set<Trait> traits, Personality p) {
		// an unresolved grievance comes first, unless they're the forgiving sort
		if (goals.active().contains(LifeGoal.SEEK_JUSTICE) && !traits.contains(Trait.FORGIVING)
				&& goals.progress(LifeGoal.SEEK_JUSTICE, in) < 1f) {
			return LifeGoal.SEEK_JUSTICE;
		}
		LifeGoal best = null;
		float bestU = -1f;
		for (LifeGoal g : goals.active()) {
			float u = urgency(g, goals.progress(g, in), traits, p);
			if (u > bestU) {
				bestU = u;
				best = g;
			}
		}
		return best;
	}
}
