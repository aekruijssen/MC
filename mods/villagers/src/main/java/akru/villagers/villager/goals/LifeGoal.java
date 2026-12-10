package akru.villagers.villager.goals;

/** Long-term goals. Progress is 0..1 from {@link GoalProgressInputs}. */
public enum LifeGoal {
	MASTER_CRAFT("Master my craft"),
	START_FAMILY("Start a family"),
	MAKE_FRIENDS("Make good friends"),
	EXPLORE("See the land beyond the village"),
	GET_RICH("Grow rich through trade"),
	EARN_RESPECT("Earn the village's respect"),
	LIVE_PEACEFULLY("Live a quiet, comfortable life"),
	/** Only from events: a loved one was killed. Never chosen at random. */
	SEEK_JUSTICE("Seek justice");

	private final String displayName;

	LifeGoal(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Whether this goal can be picked as a life goal (rather than arising from events). */
	public boolean isChosen() {
		return this != SEEK_JUSTICE;
	}

	public float progress(GoalProgressInputs in) {
		float p = switch (this) {
			case MASTER_CRAFT -> in.primarySkill() / 65f;
			case START_FAMILY -> in.children() > 0 ? 1f : in.hasPartner() ? 0.5f : 0f;
			case MAKE_FRIENDS -> in.friends() / 3f;
			case EXPLORE -> in.placesExplored() / 40f;
			case GET_RICH -> in.playerTrades() / 60f;
			case EARN_RESPECT -> (in.respect() - 40f) / 45f;
			case LIVE_PEACEFULLY -> (in.comfort() + in.security()) / 2f / 80f;
			case SEEK_JUSTICE -> in.justice();
		};
		return Math.max(0f, Math.min(1f, p));
	}
}
