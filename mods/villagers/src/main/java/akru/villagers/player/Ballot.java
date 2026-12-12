package akru.villagers.player;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A village election that players can take part in: the candidates (villagers and citizens who
 * stand), the players' votes, and the count, where every adult villager casts one vote for the
 * candidate they like best and every citizen who voted adds theirs. Pure; saved with the village.
 */
public final class Ballot {
	/** The candidates are named this many days before the vote. */
	public static final int NOTICE_DAYS = 7;
	/** How much a voter's own feelings (-100..100) count beside a candidate's standing in the village. */
	public static final double FEELINGS = 1.0;
	/** How much chance sways each voter. */
	public static final double WHIM = 0.5;

	public static final class Candidate {
		/** A villager's profile id, or a player's ref id ({@link Citizenship#PLAYER}...). */
		public String id;
		public String name;
		public boolean player;
		/** How the village as a whole rates them (villagers: respect, ~0.5..2.5; players: from standing). */
		public double appeal;

		public Candidate() {
		}

		public Candidate(String id, String name, boolean player, double appeal) {
			this.id = id;
			this.name = name;
			this.player = player;
			this.appeal = appeal;
		}
	}

	/** Day (index) of the vote, and its date. */
	public long day;
	public String date = "";
	public List<Candidate> candidates = new ArrayList<>();
	/** Player id -> the candidate id they voted for. */
	public Map<String, String> votes = new LinkedHashMap<>();

	/** A villager who votes: their profile id, and how they feel about each candidate (by candidate id), if at all. */
	public record Voter(String id, Map<String, Float> feelings) {
	}

	public record Count(@Nullable Candidate winner, @Nullable Candidate runnerUp, Map<String, Integer> tally, int players) {
		public int votes(@Nullable Candidate c) {
			return c == null ? 0 : tally.getOrDefault(c.id, 0);
		}

		/** "won with 9 votes to 6". */
		public String margin() {
			return votes(winner) + " vote" + (votes(winner) == 1 ? "" : "s") + (runnerUp != null ? " to " + votes(runnerUp) : "");
		}
	}

	/** How a player who stands appeals to the village, from their standing (-100..100). */
	public static double playerAppeal(double standing) {
		return Math.max(0, standing) / 40.0;
	}

	/** How much an incumbent gains or loses with the government's legitimacy (0..100). */
	public static double incumbency(float legitimacy) {
		return (legitimacy - 50f) / 60.0;
	}

	@Nullable
	public Candidate candidate(String idOrName) {
		for (Candidate c : candidates) {
			if (c.id.equals(idOrName)) {
				return c;
			}
		}
		for (Candidate c : candidates) {
			if (c.name.equalsIgnoreCase(idOrName)) {
				return c;
			}
		}
		return null;
	}

	public boolean stands(String id) {
		return candidates.stream().anyMatch(c -> c.id.equals(id));
	}

	/**
	 * The count. {@code incumbent} is the candidate id of the current leader (or null). Candidates vote
	 * for themselves. Votes from players who aren't among {@code citizens} don't count. Ties go to
	 * the candidate the village rates higher.
	 */
	public Count count(List<Voter> voters, @Nullable String incumbent, float legitimacy, java.util.Set<String> citizens, Random random) {
		Map<String, Integer> tally = new LinkedHashMap<>();
		candidates.forEach(c -> tally.put(c.id, 0));
		if (candidates.isEmpty()) {
			return new Count(null, null, tally, 0);
		}
		for (Voter v : voters) {
			Candidate pick = null;
			if (tally.containsKey(v.id())) {
				pick = candidate(v.id());
			} else {
				double best = -Double.MAX_VALUE;
				for (Candidate c : candidates) {
					double s = c.appeal + v.feelings().getOrDefault(c.id, 0f) / 100.0 * FEELINGS + random.nextGaussian() * WHIM;
					if (c.id.equals(incumbent)) {
						s += incumbency(legitimacy);
					}
					if (s > best) {
						best = s;
						pick = c;
					}
				}
			}
			tally.merge(pick.id, 1, Integer::sum);
		}
		int players = 0;
		for (Map.Entry<String, String> e : votes.entrySet()) {
			if (citizens.contains(e.getKey()) && tally.containsKey(e.getValue())) {
				tally.merge(e.getValue(), 1, Integer::sum);
				players++;
			}
		}
		List<Candidate> ranked = new ArrayList<>(candidates);
		ranked.sort((a, b) -> {
			int byVotes = Integer.compare(tally.get(b.id), tally.get(a.id));
			return byVotes != 0 ? byVotes : Double.compare(b.appeal, a.appeal);
		});
		return new Count(ranked.get(0), ranked.size() > 1 ? ranked.get(1) : null, tally, players);
	}
}
