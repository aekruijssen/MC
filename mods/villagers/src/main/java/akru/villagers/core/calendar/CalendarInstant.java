package akru.villagers.core.calendar;

/**
 * A point in calendar time.
 * <p>
 * Time is counted in <b>seasons</b>, not fixed days, so that every mechanic keeps working when the
 * season length changes (e.g. the player configures Serene Seasons differently). The season length
 * in effect at that moment is stored alongside, so fractions of a season stay correct.
 *
 * @param seasonIndex  absolute season count; 0 = Spring of the starting year. May be negative.
 * @param day          1-based day within the season
 * @param seasonLength number of days the season had at that moment (&gt;= 1)
 */
public record CalendarInstant(long seasonIndex, int day, int seasonLength) {

	public CalendarInstant {
		if (seasonLength < 1) {
			throw new IllegalArgumentException("seasonLength must be >= 1");
		}
		day = Math.max(1, Math.min(day, seasonLength));
	}

	public Season season() {
		return Season.ofIndex(seasonIndex);
	}

	public int year(int startingYear) {
		return startingYear + (int) Math.floorDiv(seasonIndex, 4L);
	}

	public CalendarDate toDate(int startingYear) {
		return new CalendarDate(year(startingYear), season(), day);
	}

	/** Position as a fractional season count (start of the season = whole number). */
	public double asSeasons() {
		return seasonIndex + (day - 1) / (double) seasonLength;
	}

	/** Seasons elapsed from {@code earlier} to this instant (can be fractional, may be negative). */
	public double seasonsSince(CalendarInstant earlier) {
		return asSeasons() - earlier.asSeasons();
	}

	/** One day later, rolling over into the next season (with {@code nextSeasonLength} days) if needed. */
	public CalendarInstant plusDay(int nextSeasonLength) {
		if (day >= seasonLength) {
			return new CalendarInstant(seasonIndex + 1, 1, nextSeasonLength);
		}
		return new CalendarInstant(seasonIndex, day + 1, seasonLength);
	}

	/** The instant a fractional number of seasons before this one, assuming the current season length throughout. */
	public CalendarInstant minusSeasons(double seasons) {
		double target = asSeasons() - seasons + 1e-9; // tolerate floating-point error at day boundaries
		long idx = (long) Math.floor(target);
		int d = Math.min(seasonLength, 1 + (int) Math.floor((target - idx) * seasonLength));
		return new CalendarInstant(idx, d, seasonLength);
	}

	/** The instant a fractional number of seasons after this one. */
	public CalendarInstant plusSeasons(double seasons) {
		return minusSeasons(-seasons);
	}

	public static CalendarInstant of(CalendarDate date, int startingYear, int seasonLength) {
		long idx = (long) (date.year() - startingYear) * 4L + date.season().ordinal();
		return new CalendarInstant(idx, date.day(), seasonLength);
	}
}
