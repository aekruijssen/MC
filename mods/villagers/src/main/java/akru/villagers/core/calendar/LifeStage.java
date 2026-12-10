package akru.villagers.core.calendar;

/**
 * The six life stages of a villager. Lengths are in seasons so they follow the configured season
 * length (including Serene Seasons' settings).
 *
 * <pre>
 * Baby         1 season
 * Child        3 seasons
 * Teenager     1 year   (4 seasons)
 * Young adult  2 years  (8 seasons)
 * Adult        2 years  (8 seasons)
 * Elder        1 year   (4 seasons)
 * Natural death after 7 years (28 seasons)
 * </pre>
 */
public enum LifeStage {
	BABY("Baby", 1),
	CHILD("Child", 3),
	TEENAGER("Teenager", 4),
	YOUNG_ADULT("Young adult", 8),
	ADULT("Adult", 8),
	ELDER("Elder", 4);

	/** Total natural lifespan in seasons. */
	public static final int LIFESPAN_SEASONS = 28;

	private final String displayName;
	private final int lengthSeasons;

	LifeStage(String displayName, int lengthSeasons) {
		this.displayName = displayName;
		this.lengthSeasons = lengthSeasons;
	}

	public String displayName() {
		return displayName;
	}

	public int lengthSeasons() {
		return lengthSeasons;
	}

	/** Seasons from birth at which this stage begins. */
	public int startSeasons() {
		int start = 0;
		for (LifeStage s : values()) {
			if (s == this) {
				return start;
			}
			start += s.lengthSeasons;
		}
		throw new AssertionError();
	}

	public boolean isAdult() {
		return ordinal() >= YOUNG_ADULT.ordinal();
	}

	/**
	 * Stage and progress (0..1) for a villager who has lived {@code seasonsAlive} seasons.
	 * Values below zero clamp to the start of Baby; values past the lifespan report Elder at 100%
	 * with {@link Info#pastLifespan()} set.
	 */
	public static Info at(double seasonsAlive) {
		double t = Math.max(0, seasonsAlive);
		double start = 0;
		for (LifeStage s : values()) {
			double end = start + s.lengthSeasons;
			if (t < end) {
				return new Info(s, (t - start) / s.lengthSeasons, false);
			}
			start = end;
		}
		return new Info(ELDER, 1.0, true);
	}

	/** @param progress 0..1 within the stage; use for "young end" vs "nearly next stage" behaviour. */
	public record Info(LifeStage stage, double progress, boolean pastLifespan) {
		public int progressPercent() {
			return (int) Math.floor(progress * 100);
		}
	}
}
