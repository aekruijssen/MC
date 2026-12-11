package akru.villagers.village.society;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.Season;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A holiday the village keeps every year. */
public final class Festival {
	private static final Pattern WHEN = Pattern.compile("^(Sp|Su|Fa|Wi)(\\d+)$", Pattern.CASE_INSENSITIVE);

	public enum Kind {
		SEASONAL("Seasonal festival"), HARVEST("Harvest festival"), MIDWINTER("Midwinter"), FOUNDING("Founding day"),
		REMEMBRANCE("Day of remembrance"), HOLY_DAY("Holy day"), GUILD("Guild day"), FAIR("Fair"), RITE("Rite of passage");

		private final String displayName;

		Kind(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public String key;
	public String name;
	public Kind kind = Kind.SEASONAL;
	/** Season code and day, e.g. "Fa20". */
	public String when;
	public int days = 1;
	public String description;
	public List<String> customs = new ArrayList<>();
	/** Why it began. */
	@Nullable
	public String origin;
	/** When it was first held. */
	public String since;
	@Nullable
	public String faith;
	@Nullable
	public String organization;

	@Nullable
	public Season season() {
		Matcher m = WHEN.matcher(when == null ? "" : when.trim());
		return m.matches() ? Season.fromCode(m.group(1)) : null;
	}

	public int day() {
		Matcher m = WHEN.matcher(when == null ? "" : when.trim());
		return m.matches() ? Math.max(1, Integer.parseInt(m.group(2))) : 1;
	}

	public boolean valid() {
		return season() != null;
	}

	/** When it starts this year (in the year of {@code now}). */
	@Nullable
	public CalendarInstant thisYear(CalendarInstant now) {
		Season s = season();
		if (s == null) {
			return null;
		}
		long yearStart = Math.floorDiv(now.seasonIndex(), 4L) * 4L;
		return new CalendarInstant(yearStart + s.ordinal(), Math.min(day(), now.seasonLength()), now.seasonLength());
	}

	/** True while the festival is on. */
	public boolean isOn(CalendarInstant now) {
		CalendarInstant start = thisYear(now);
		if (start == null) {
			return false;
		}
		double since = now.asSeasons() - start.asSeasons();
		double length = Math.max(1, days) / (double) now.seasonLength();
		// a festival late in Winter can run on into the next year
		return (since >= -1e-9 && since < length - 1e-9) || (since + 4 >= -1e-9 && since + 4 < length - 1e-9);
	}

	/** The next time it starts, today included if it starts today. */
	@Nullable
	public CalendarInstant next(CalendarInstant now) {
		CalendarInstant start = thisYear(now);
		if (start == null) {
			return null;
		}
		if (start.asSeasons() < now.asSeasons() - 1e-9) {
			start = new CalendarInstant(start.seasonIndex() + 4, start.day(), start.seasonLength());
		}
		return start;
	}

	/** Whole days from {@code now} to the next start. */
	public int daysUntil(CalendarInstant now) {
		CalendarInstant n = next(now);
		return n == null ? -1 : (int) Math.round((n.asSeasons() - now.asSeasons()) * now.seasonLength());
	}
}
