package akru.villagers.villager.social;

/** Kinds of memories and their default emotional weight (-1..1). */
public enum MemoryType {
	BORN_CHILD(0.7f, true),
	RELATIVE_DIED(-0.9f, true),
	FRIEND_DIED(-0.5f, false),
	ATTACKED(-0.6f, false),
	TRADED_WITH(0.08f, false),
	CURED(0.6f, true),
	ZOMBIFIED(-0.7f, true),
	GOAL_ACHIEVED(0.6f, true),
	PROMOTED(0.4f, false),
	NEW_FRIEND(0.25f, false),
	FOUND_PARTNER(0.8f, true),
	QUARREL(-0.3f, false),
	GIFT_RECEIVED(0.2f, false),
	HELPED_BY(0.5f, false),
	WRONGED_BY(-0.9f, true),
	JUSTICE_DONE(0.5f, true),
	CELEBRATED(0.3f, false),
	ARRIVED(0.4f, true),
	SAW_FRIEND_LEAVE(-0.3f, false),
	RECONCILED(0.35f, false);

	private final float weight;
	private final boolean lifeEvent;

	MemoryType(float weight, boolean lifeEvent) {
		this.weight = weight;
		this.lifeEvent = lifeEvent;
	}

	public float defaultWeight() {
		return weight;
	}

	/** Life events are never forgotten entirely (their feelings fade, the fact stays). */
	public boolean isLifeEvent() {
		return lifeEvent;
	}
}
