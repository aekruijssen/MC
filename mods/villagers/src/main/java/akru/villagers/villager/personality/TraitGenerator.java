package akru.villagers.villager.personality;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Picks 1-3 traits. Traits are partly inherited (each parent trait has a {@link #INHERIT_CHANCE}
 * chance to pass on), partly cultural ({@code cultureBias} multiplies a trait's weight) and partly
 * follow personality (a bold villager is more likely Brave than Coward).
 */
public final class TraitGenerator {
	public static final double INHERIT_CHANCE = 0.35;

	private TraitGenerator() {
	}

	public static Set<Trait> generate(Random random, Personality personality, Map<Trait, Double> cultureBias,
			Collection<Set<Trait>> parentTraits) {
		int count = pickCount(random);
		EnumSet<Trait> chosen = EnumSet.noneOf(Trait.class);

		for (Set<Trait> parent : parentTraits) {
			for (Trait t : parent) {
				if (chosen.size() < count && random.nextDouble() < INHERIT_CHANCE && compatible(chosen, t)) {
					chosen.add(t);
				}
			}
		}
		while (chosen.size() < count) {
			List<Trait> options = new ArrayList<>();
			List<Double> weights = new ArrayList<>();
			double total = 0;
			for (Trait t : Trait.values()) {
				if (!compatible(chosen, t)) {
					continue;
				}
				double w = weight(t, personality) * cultureBias.getOrDefault(t, 1.0);
				if (w <= 0) {
					continue;
				}
				options.add(t);
				weights.add(w);
				total += w;
			}
			if (options.isEmpty()) {
				break;
			}
			double r = random.nextDouble() * total;
			for (int i = 0; i < options.size(); i++) {
				r -= weights.get(i);
				if (r <= 0 || i == options.size() - 1) {
					chosen.add(options.get(i));
					break;
				}
			}
		}
		return chosen;
	}

	static int pickCount(Random random) {
		double r = random.nextDouble();
		return r < 0.4 ? 1 : r < 0.8 ? 2 : 3;
	}

	public static boolean compatible(Set<Trait> chosen, Trait t) {
		return !chosen.contains(t) && (t.opposite() == null || !chosen.contains(t.opposite()));
	}

	/** How much personality favours a trait (never below 0.1). */
	static double weight(Trait t, Personality p) {
		double w = switch (t) {
			case BRAVE -> 1 + p.get(Axis.BOLDNESS);
			case COWARD -> 1 - p.get(Axis.BOLDNESS);
			case WANDERER -> 1 + p.get(Axis.CURIOSITY);
			case HOMEBODY -> 1 - p.get(Axis.CURIOSITY);
			case AMBITIOUS -> 1 + p.get(Axis.DILIGENCE);
			case GOSSIP, ROMANTIC -> 1 + p.get(Axis.WARMTH);
			case GRUDGE_HOLDER -> 1 - p.get(Axis.TEMPER);
			case FORGIVING -> 1 + p.get(Axis.TEMPER);
			default -> 1;
		};
		return Math.max(0.1, w);
	}
}
