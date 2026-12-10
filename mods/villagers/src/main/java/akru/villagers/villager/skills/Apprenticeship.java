package akru.villagers.villager.skills;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.UUID;

/** Finds a mentor: the most skilled master of the same skill in the village (not yourself). */
public final class Apprenticeship {
	private Apprenticeship() {
	}

	/** A possible mentor. */
	public record Candidate(UUID id, Skill primary, float level, boolean adult) {
	}

	/** Only apprentices and journeymen look for mentors. */
	public static boolean wantsMentor(JobRank rank) {
		return rank == JobRank.APPRENTICE || rank == JobRank.JOURNEYMAN;
	}

	@Nullable
	public static UUID findMentor(UUID self, Skill skill, Collection<Candidate> candidates) {
		Candidate best = null;
		for (Candidate c : candidates) {
			if (c.id().equals(self) || !c.adult() || c.primary() != skill || JobRank.of(true, c.level()) != JobRank.MASTER) {
				continue;
			}
			if (best == null || c.level() > best.level()) {
				best = c;
			}
		}
		return best == null ? null : best.id();
	}
}
