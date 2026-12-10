package akru.villagers.core.calendar;

/** The four seasons of the villagers calendar, with their short codes used in YearSeasonDay dates. */
public enum Season {
	SPRING("Sp", "Spring"),
	SUMMER("Su", "Summer"),
	FALL("Fa", "Fall"),
	WINTER("Wi", "Winter");

	private final String code;
	private final String displayName;

	Season(String code, String displayName) {
		this.code = code;
		this.displayName = displayName;
	}

	public String code() {
		return code;
	}

	public String displayName() {
		return displayName;
	}

	public Season next() {
		return values()[(ordinal() + 1) % 4];
	}

	public static Season fromCode(String code) {
		for (Season s : values()) {
			if (s.code.equalsIgnoreCase(code)) {
				return s;
			}
		}
		throw new IllegalArgumentException("Unknown season code: " + code);
	}

	/** Season for an absolute season index (0 = Spring of the starting year). Works for negative indices. */
	public static Season ofIndex(long seasonIndex) {
		return values()[(int) Math.floorMod(seasonIndex, 4L)];
	}
}
