package akru.villagers.village.economy;

import java.util.Map;

/**
 * What hard times do to a village's day: how much of each raw good the land gives (1 normal),
 * extra cold (0..1), and the share of people too sick to work (0..1). Pure.
 */
public record Hardship(Map<Good, Double> yield, double cold, double sick) {
	public static final Hardship NONE = new Hardship(Map.of(), 0, 0);

	public double yield(Good g) {
		return yield.getOrDefault(g, 1.0);
	}
}
