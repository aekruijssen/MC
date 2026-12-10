package akru.villagers.villager.social;

/** Lasting facts about a relationship (friend/rival are derived from affinity instead). */
public enum RelationTag {
	PARENT("Parent"),
	CHILD("Child"),
	SIBLING("Sibling"),
	PARTNER("Partner"),
	MENTOR("Mentor"),
	APPRENTICE("Apprentice"),
	PLAYER("Player"),
	/** They killed someone this villager loved, and haven't made amends. */
	WRONGED_BY("Wronged them");

	private final String displayName;

	RelationTag(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	public boolean isFamily() {
		return this == PARENT || this == CHILD || this == SIBLING || this == PARTNER;
	}
}
