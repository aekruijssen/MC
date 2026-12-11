package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

/**
 * A political tie between two parties: organizations (by key) or families ({@code "family:Reed"}).
 */
public final class Tie {
	public enum Kind {
		ALLIANCE("Alliance"), RIVALRY("Rivalry"), FEUD("Feud");

		private final String displayName;

		Kind(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public String a;
	public String aName;
	public String b;
	public String bName;
	public Kind kind = Kind.RIVALRY;
	@Nullable
	public String about;
	public String since;
	/** 0..100. */
	public float strength = 50f;

	public static String family(String familyName) {
		return "family:" + familyName;
	}
}
