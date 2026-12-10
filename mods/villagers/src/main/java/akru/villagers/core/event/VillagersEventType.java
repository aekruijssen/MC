package akru.villagers.core.event;

/** Kinds of notable things that happen. Grows with each phase. */
public enum VillagersEventType {
	// calendar
	SEASON_CHANGED(false),
	YEAR_CHANGED(false),
	// villagers
	VILLAGER_RECORDED(false),
	VILLAGER_BORN(true),
	VILLAGER_DIED(true),
	VILLAGER_ZOMBIFIED(true),
	VILLAGER_CURED(true),
	VILLAGER_JOINED_VILLAGE(false),
	VILLAGER_RENAMED(false),
	VILLAGER_GREW_UP(false),
	VILLAGER_GOAL_ACHIEVED(false),
	VILLAGER_PROMOTED(false),
	VILLAGER_NEW_FRIEND(false),
	VILLAGER_PARTNERED(true),
	VILLAGER_QUARREL(false),
	VILLAGER_SPECIALISED(false),
	VILLAGER_REQUEST(false),
	VILLAGER_HELPED(false),
	VILLAGER_SEEKS_JUSTICE(true),
	VILLAGER_JUSTICE_DONE(true),
	// villages
	VILLAGE_RECORDED(true);

	private final boolean chronicle;

	VillagersEventType(boolean chronicle) {
		this.chronicle = chronicle;
	}

	/** Whether this event belongs in a village's chronicle (curated history), not just the raw log. */
	public boolean isChronicleWorthy() {
		return chronicle;
	}
}
