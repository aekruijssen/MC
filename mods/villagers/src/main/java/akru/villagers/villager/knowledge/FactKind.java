package akru.villagers.villager.knowledge;

/** Kinds of things a villager can know. (People they know are their relationships.) */
public enum FactKind {
	PLACE("Places"),
	RUMOUR("Rumours"),
	TECHNIQUE("Techniques"),
	/** Stories passed down: how the village was founded, the great raid... */
	LORE("Lore");

	private final String displayName;

	FactKind(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
