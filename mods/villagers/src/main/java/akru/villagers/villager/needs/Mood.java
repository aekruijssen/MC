package akru.villagers.villager.needs;

/** Overall mood levels, from a 0..100 mood score. */
public enum Mood {
	MISERABLE("Miserable", 0),
	STRESSED("Stressed", 25),
	UNEASY("Uneasy", 40),
	CONTENT("Content", 55),
	HAPPY("Happy", 72),
	INSPIRED("Inspired", 88);

	private final String displayName;
	private final int minScore;

	Mood(String displayName, int minScore) {
		this.displayName = displayName;
		this.minScore = minScore;
	}

	public String displayName() {
		return displayName;
	}

	public static Mood ofScore(float score) {
		Mood result = MISERABLE;
		for (Mood m : values()) {
			if (score >= m.minScore) {
				result = m;
			}
		}
		return result;
	}

	/** A representative 0..100 score for this mood (the middle of its band). */
	public float typicalScore() {
		int next = ordinal() + 1 < values().length ? values()[ordinal() + 1].minScore : 100;
		return (minScore + next) / 2f;
	}

		public boolean isGood() {
		return this == HAPPY || this == INSPIRED;
	}

	public boolean isBad() {
		return this == MISERABLE || this == STRESSED;
	}
}
