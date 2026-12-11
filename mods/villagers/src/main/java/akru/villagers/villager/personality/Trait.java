package akru.villagers.villager.personality;

import org.jetbrains.annotations.Nullable;

/**
 * Discrete character traits (1-3 per villager). Their effects are applied by the needs, mood,
 * relationship, memory, decision and price logic, each of which documents what it reads.
 */
public enum Trait {
	GREEDY("Greedy", "Drives a hard bargain; wants comfort and wealth."),
	PIOUS("Pious", "Devout; keeps the holy days and may serve the faith."),
	GOSSIP("Gossip", "Loves talking; makes acquaintances quickly."),
	BRAVE("Brave", "Doesn't flee easily; feels safe more often."),
	COWARD("Coward", "Frightened by danger; seeks safety early."),
	GREEN_THUMB("Green thumb", "Learns farming fast."),
	NIGHT_OWL("Night owl", "Needs less rest; stays up late."),
	HOMEBODY("Homebody", "Prefers home and comfort; dislikes wandering."),
	WANDERER("Wanderer", "Restless; likes to roam and explore."),
	AMBITIOUS("Ambitious", "Wants respect and mastery."),
	HONEST("Honest", "Fair dealer; dislikes schemers."),
	SCHEMER("Schemer", "Self-interested; distrusted by the honest."),
	ROMANTIC("Romantic", "Values love and family."),
	GRUDGE_HOLDER("Grudge-holder", "Never forgets a wrong."),
	FORGIVING("Forgiving", "Lets go of grudges quickly.");

	private final String displayName;
	private final String description;

	Trait(String displayName, String description) {
		this.displayName = displayName;
		this.description = description;
	}

	public String displayName() {
		return displayName;
	}

	public String description() {
		return description;
	}

	/** The trait this one can't be combined with, if any. */
	@Nullable
	public Trait opposite() {
		return switch (this) {
			case BRAVE -> COWARD;
			case COWARD -> BRAVE;
			case HOMEBODY -> WANDERER;
			case WANDERER -> HOMEBODY;
			case HONEST -> SCHEMER;
			case SCHEMER -> HONEST;
			case GRUDGE_HOLDER -> FORGIVING;
			case FORGIVING -> GRUDGE_HOLDER;
			default -> null;
		};
	}

	/** Lower-case id used in data files, e.g. "green_thumb". */
	public String id() {
		return name().toLowerCase();
	}

	@Nullable
	public static Trait byId(String id) {
		for (Trait t : values()) {
			if (t.id().equals(id)) {
				return t;
			}
		}
		return null;
	}
}
