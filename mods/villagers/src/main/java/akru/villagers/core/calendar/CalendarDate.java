package akru.villagers.core.calendar;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A human-readable date in YearSeasonDay form, e.g. {@code 22Sp17} = year 22, Spring, day 17.
 * Days are 1-based. Years can be zero or negative for dates before the configured starting year.
 */
public record CalendarDate(int year, Season season, int day) {
	private static final Pattern FORMAT = Pattern.compile("^(-?\\d+)(Sp|Su|Fa|Wi)(\\d+)$", Pattern.CASE_INSENSITIVE);

	public String format() {
		return year + season.code() + day;
	}

	/** Long form, e.g. "Spring 17, Year 22". */
	public String formatLong() {
		return season.displayName() + " " + day + ", Year " + year;
	}

	public static CalendarDate parse(String text) {
		Matcher m = FORMAT.matcher(text.trim());
		if (!m.matches()) {
			throw new IllegalArgumentException("Not a YearSeasonDay date: " + text);
		}
		return new CalendarDate(Integer.parseInt(m.group(1)), Season.fromCode(m.group(2)), Integer.parseInt(m.group(3)));
	}

	@Override
	public String toString() {
		return format();
	}
}
