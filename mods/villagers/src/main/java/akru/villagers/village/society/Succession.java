package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

/**
 * Who leads next. Shared by the history generator and the live game, so both pick leaders the same
 * way. Pure logic.
 */
public final class Succession {
	private Succession() {
	}

	/**
	 * Someone who could lead. Ages are in seasons. Personality axes are -1..1 (temper: +1 calm).
	 * {@code parents} are their parents' ids (for hereditary succession).
	 */
	public record Candidate(String id, String name, double age, float skill, float boldness, float warmth, float temper,
			float diligence, float curiosity, boolean pious, boolean clergy, boolean guildLeader) {
	}

	/** Standing in the community: age, mastery, warmth and diligence. */
	public static double respect(Candidate c) {
		return Math.min(c.age(), 26) / 26.0 * 0.8 + c.skill() / 100.0 + c.warmth() * 0.4 + c.diligence() * 0.3 + c.temper() * 0.2;
	}

	/** How much strength someone has behind them. */
	public static double might(Candidate c) {
		double prime = c.age() >= 24 ? 0.5 : 1.0;
		return (c.boldness() * 1.2 - c.temper() * 0.4 + c.skill() / 150.0) * prime;
	}

	public record Outcome(@Nullable Candidate leader, @Nullable Candidate runnerUp, String how) {
	}

	/**
	 * Choose a leader among {@code adults}. {@code previous} is the last leader's id (for heirs),
	 * {@code parentsOf} gives anyone's parents' ids (living or dead).
	 */
	public static Outcome choose(GovernmentType type, List<Candidate> adults, @Nullable String previous,
			Function<String, List<String>> parentsOf, Random random) {
		if (adults.isEmpty()) {
			return new Outcome(null, null, "nobody could lead");
		}
		switch (type) {
			case ELDER_COUNCIL -> {
				// the council's most respected elder (being older than late adulthood counts no further)
				Candidate best = max(adults, c -> Math.min(c.age(), 22) / 22.0 * 1.5 + respect(c) * 1.5);
				return new Outcome(best, null, "chosen by the council");
			}
			case HEREDITARY_CHIEF -> {
				if (previous != null) {
					Candidate heir = heir(previous, adults, parentsOf);
					if (heir != null) {
						return new Outcome(heir, null, "as heir");
					}
				}
				Candidate best = max(adults, c -> respect(c) + might(c) * 0.5 + random.nextDouble() * 0.3);
				return new Outcome(best, null, previous == null ? "as the first of the line" : "founding a new line, as there was no heir");
			}
			case GUILD_OLIGARCHY -> {
				List<Candidate> masters = adults.stream().filter(Candidate::guildLeader).toList();
				Candidate best = max(masters.isEmpty() ? adults : masters, c -> c.skill() + respect(c) * 10);
				return new Outcome(best, null, "as the foremost guildmaster");
			}
			case THEOCRACY -> {
				List<Candidate> pool = adults.stream().filter(Candidate::clergy).toList();
				if (pool.isEmpty()) {
					pool = adults.stream().filter(Candidate::pious).toList();
				}
				Candidate best = max(pool.isEmpty() ? adults : pool, c -> respect(c) - c.curiosity() * 0.3);
				return new Outcome(best, null, "as the head of the faith");
			}
			case STRONGMAN -> {
				Candidate best = max(adults, c -> might(c) + random.nextDouble() * 0.4);
				return new Outcome(best, null, "by strength");
			}
			default -> {
				return elect(adults, null, 50f, random);
			}
		}
	}

	/** A vote: up to three stand, the most respected (with some luck) wins. An incumbent gains or loses by legitimacy. */
	public static Outcome elect(List<Candidate> adults, @Nullable Candidate incumbent, float legitimacy, Random random) {
		if (adults.isEmpty()) {
			return new Outcome(null, null, "nobody stood");
		}
		java.util.Map<Candidate, Double> appeal = new java.util.IdentityHashMap<>();
		for (Candidate c : adults) {
			appeal.put(c, respect(c) + random.nextDouble() * 0.5);
		}
		List<Candidate> standing = new ArrayList<>(adults);
		standing.sort(Comparator.comparingDouble((Candidate c) -> -appeal.get(c)));
		standing = new ArrayList<>(standing.subList(0, Math.min(3, standing.size())));
		if (incumbent != null && adults.contains(incumbent) && !standing.contains(incumbent)) {
			standing.add(incumbent);
		}
		Candidate best = null;
		Candidate second = null;
		double bestVotes = -1e9;
		double secondVotes = -1e9;
		for (Candidate c : standing) {
			double votes = respect(c) + random.nextDouble() * 0.6;
			if (incumbent != null && c.id().equals(incumbent.id())) {
				votes += (legitimacy - 50f) / 60.0;
			}
			if (votes > bestVotes) {
				second = best;
				secondVotes = bestVotes;
				best = c;
				bestVotes = votes;
			} else if (votes > secondVotes) {
				second = c;
				secondVotes = votes;
			}
		}
		return new Outcome(best, second, "by election");
	}

	/** The eldest adult descendant of {@code leader} (children before grandchildren), else of their parents (a sibling's line). */
	@Nullable
	public static Candidate heir(String leader, List<Candidate> adults, Function<String, List<String>> parentsOf) {
		Candidate c = nearestDescendant(List.of(leader), adults, parentsOf);
		if (c != null) {
			return c;
		}
		List<String> parents = parentsOf.apply(leader);
		if (parents == null || parents.isEmpty()) {
			return null;
		}
		return nearestDescendant(parents, adults, parentsOf);
	}

	@Nullable
	private static Candidate nearestDescendant(List<String> roots, List<Candidate> adults, Function<String, List<String>> parentsOf) {
		Candidate best = null;
		int bestDepth = Integer.MAX_VALUE;
		for (Candidate c : adults) {
			if (roots.contains(c.id())) {
				continue;
			}
			int depth = depth(c.id(), roots, parentsOf, 1);
			if (depth > 0 && (depth < bestDepth || (depth == bestDepth && c.age() > best.age()))) {
				best = c;
				bestDepth = depth;
			}
		}
		return best;
	}

	/** Generations from {@code id} up to one of {@code roots} (1 = child), or -1. */
	private static int depth(String id, List<String> roots, Function<String, List<String>> parentsOf, int generation) {
		if (generation > 4) {
			return -1;
		}
		List<String> parents = parentsOf.apply(id);
		if (parents == null) {
			return -1;
		}
		int best = -1;
		for (String p : parents) {
			if (roots.contains(p)) {
				return generation;
			}
			int d = depth(p, roots, parentsOf, generation + 1);
			if (d > 0 && (best < 0 || d < best)) {
				best = d;
			}
		}
		return best;
	}

	private static Candidate max(List<Candidate> list, java.util.function.ToDoubleFunction<Candidate> score) {
		Candidate best = null;
		double bestScore = -Double.MAX_VALUE;
		for (Candidate c : list) {
			double s = score.applyAsDouble(c);
			if (s > bestScore) {
				best = c;
				bestScore = s;
			}
		}
		return best;
	}
}
