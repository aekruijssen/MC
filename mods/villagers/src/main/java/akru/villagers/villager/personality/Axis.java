package akru.villagers.villager.personality;

/** Personality axes. Values run -1..1; positive means the first label. */
public enum Axis {
	BOLDNESS("Bold", "Cautious"),
	WARMTH("Warm", "Cold"),
	DILIGENCE("Diligent", "Idle"),
	CURIOSITY("Curious", "Traditional"),
	TEMPER("Calm", "Volatile");

	private final String positive;
	private final String negative;

	Axis(String positive, String negative) {
		this.positive = positive;
		this.negative = negative;
	}

	public String positive() {
		return positive;
	}

	public String negative() {
		return negative;
	}

	/** e.g. "Very bold", "Slightly cautious", or null when close to neutral. */
	public String describe(float value) {
		float a = Math.abs(value);
		if (a < 0.2f) {
			return null;
		}
		String word = (value > 0 ? positive : negative).toLowerCase();
		String strength = a >= 0.7f ? "Very " : a >= 0.4f ? "" : "Slightly ";
		String text = strength + word;
		return Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}
}
