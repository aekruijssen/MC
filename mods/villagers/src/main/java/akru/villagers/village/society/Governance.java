package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Who leads a village, how, and by what rules. */
public final class Governance {
	public enum Policy {
		TAXES("Stores levy"), TRADE("Openness to trade"), DEFENCE("Defence"), FESTIVALS("Festival spending"),
		BUILDING("Building"), OUTSIDERS("Welcome for outsiders");

		private final String displayName;

		Policy(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}

		public String id() {
			return name().toLowerCase();
		}
	}

	/** One person's time in office. */
	public static final class Term {
		public Ref person;
		public String title;
		public GovernmentType type;
		public String from;
		@Nullable
		public String to;
		/** How it ended: "died", "lost the election to X", "stepped down", "overthrown by X", ... */
		@Nullable
		public String ended;
	}

	public static final class Law {
		public String name;
		public String text;
		public String enacted;
		@Nullable
		public Ref by;
		/** Why it was made, if there was a reason. */
		@Nullable
		public String why;
		@Nullable
		public String repealed;
	}

	public GovernmentType type = GovernmentType.ELDER_COUNCIL;
	public String leaderTitle;
	@Nullable
	public Ref leader;
	public String since;
	public String councilName;
	public List<Ref> council = new ArrayList<>();
	/** 0..100: how far people accept the leadership. */
	public float legitimacy = 60f;
	/** {@link Policy#id()} -> 0..100. */
	public Map<String, Float> policies = new LinkedHashMap<>();
	/** Years between elections (elected mayors only). */
	public int termYears;
	@Nullable
	public String nextElection;
	/** Every term in office, oldest first; the last one is the current leader's if they're in office. */
	public List<Term> terms = new ArrayList<>();
	public List<Law> laws = new ArrayList<>();

	public String title() {
		return leaderTitle != null && !leaderTitle.isBlank() ? leaderTitle : type.defaultTitle();
	}

	public float policy(Policy p) {
		Float f = policies.get(p.id());
		return f == null ? 50f : f;
	}

	public void setPolicy(Policy p, float v) {
		policies.put(p.id(), Math.max(0f, Math.min(100f, v)));
	}

	@Nullable
	public Term currentTerm() {
		if (terms.isEmpty()) {
			return null;
		}
		Term t = terms.get(terms.size() - 1);
		return t.to == null ? t : null;
	}
}
