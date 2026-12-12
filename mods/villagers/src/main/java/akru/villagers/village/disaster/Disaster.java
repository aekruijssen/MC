package akru.villagers.village.disaster;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.environment.Hazard;
import akru.villagers.village.society.HistoricalEvent;
import org.jetbrains.annotations.Nullable;

/** A disaster that has struck a village: what, when, how bad, and for how long. Saved with the village. */
public final class Disaster {
	public enum Kind {
		/** Anywhere; worse where the land is dry and wooded. */
		FIRE("Fire", "fire", HistoricalEvent.Kind.FIRE, null, 0.25, 1, 1),
		FLOOD("Flood", "flood", HistoricalEvent.Kind.FLOOD, Hazard.FLOOD, 0.3, 3, 6),
		DROUGHT("Drought", "drought", HistoricalEvent.Kind.DROUGHT, Hazard.DROUGHT, 0.3, 15, 30),
		HARSH_WINTER("Harsh winter", "harsh winter", HistoricalEvent.Kind.HARSH_WINTER, Hazard.HARSH_WINTER, 0.35, 10, 25),
		STORM("Storm", "storm", HistoricalEvent.Kind.STORM, Hazard.STORMS, 0.4, 2, 4),
		ROCKFALL("Rockfall", "rockfall", HistoricalEvent.Kind.OTHER, Hazard.MOUNTAIN_FALLS, 0.15, 1, 1),
		/** Anywhere; likelier when people are crowded and hungry. */
		SICKNESS("Sickness", "sickness", HistoricalEvent.Kind.SICKNESS, null, 0.15, 7, 15);

		private final String displayName;
		private final String noun;
		public final HistoricalEvent.Kind event;
		/** The land must have this hazard, or null if it can happen anywhere. */
		@Nullable
		public final Hazard hazard;
		/** How often it strikes a village that's prone to it, per year. */
		public final double perYear;
		public final int minDays;
		public final int maxDays;

		Kind(String displayName, String noun, HistoricalEvent.Kind event, @Nullable Hazard hazard, double perYear, int minDays, int maxDays) {
			this.displayName = displayName;
			this.noun = noun;
			this.event = event;
			this.hazard = hazard;
			this.perYear = perYear;
			this.minDays = minDays;
			this.maxDays = maxDays;
		}

		public String displayName() {
			return displayName;
		}

		/** "the flood", for "after the flood". */
		public String noun() {
			return noun;
		}

		public String id() {
			return name().toLowerCase();
		}

		/** How much likelier in this season (0: never). */
		public double season(Season s) {
			return switch (this) {
				case FIRE -> s == Season.SUMMER ? 1.6 : 0.8;
				case FLOOD -> s == Season.SPRING ? 2.2 : s == Season.FALL ? 1.0 : s == Season.WINTER ? 0.5 : 0.3;
				case DROUGHT -> s == Season.SUMMER ? 3.0 : s == Season.FALL ? 0.6 : s == Season.SPRING ? 0.4 : 0;
				case HARSH_WINTER -> s == Season.WINTER ? 4.0 : 0;
				case STORM -> s == Season.FALL ? 1.8 : s == Season.WINTER ? 1.6 : 0.3;
				case ROCKFALL -> s == Season.SPRING ? 1.8 : 0.8;
				case SICKNESS -> s == Season.WINTER ? 1.8 : s == Season.FALL ? 1.2 : 0.6;
			};
		}
	}

	public Kind kind;
	public String started = "";
	public long startDay;
	public int days;
	/** 0..1. */
	public float severity;

	public Disaster() {
	}

	public Disaster(Kind kind, String started, long startDay, int days, float severity) {
		this.kind = kind;
		this.started = started;
		this.startDay = startDay;
		this.days = days;
		this.severity = severity;
	}

	public boolean over(long today) {
		return today >= startDay + days;
	}

	public long daysLeft(long today) {
		return Math.max(0, startDay + days - today);
	}

	/** "a bad flood". */
	public String describe() {
		String how = severity >= 0.75f ? "terrible " : severity >= 0.5f ? "bad " : "";
		return (how.isEmpty() ? "a " : "a " + how) + kind.noun();
	}
}
