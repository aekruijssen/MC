package akru.villagers.villager;

public enum ProfileStatus {
	/** A living villager entity. */
	ALIVE,
	/** Turned into a zombie villager; can come back if cured. */
	ZOMBIFIED,
	/** Turned into something else for good (e.g. a witch). */
	TRANSFORMED,
	/** Dead. Kept as a historical record. */
	DEAD,
	/** Left for distant lands (no entity in this world). Kept as a historical record. */
	MOVED_AWAY
}
