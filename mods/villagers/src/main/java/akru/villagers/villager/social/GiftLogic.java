package akru.villagers.villager.social;

import akru.villagers.villager.personality.Trait;

import java.util.Set;

/** How much a gift from a player is appreciated. */
public final class GiftLogic {
	/** A second gift the same day counts this much. */
	public static final float REPEAT_FACTOR = 0.25f;

	private GiftLogic() {
	}

	public enum Kind {
		FOOD, FLOWER, VALUABLE, OTHER
	}

	/** Affinity gained (0 = not wanted). {@code foodValue} is the food's hunger points. */
	public static float affinity(Kind kind, int foodValue, Set<Trait> traits, boolean sameDay) {
		float v = switch (kind) {
			case FOOD -> 2f + Math.min(6, foodValue) * 0.6f;
			case FLOWER -> traits.contains(Trait.ROMANTIC) ? 9f : 4f;
			case VALUABLE -> traits.contains(Trait.GREEDY) ? 12f : 6f;
			case OTHER -> 0f;
		};
		return sameDay ? v * REPEAT_FACTOR : v;
	}
}
