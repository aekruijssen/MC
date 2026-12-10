package akru.villagers.core.calendar;

/**
 * The running calendar. Pure logic (no Minecraft types) so it can be unit-tested and used by the
 * headless simulation harness.
 * <p>
 * The calendar only ever moves forward: setting the world time backwards does not un-age anyone.
 */
public final class CalendarState {
	private CalendarInstant now;
	private long lastWorldDay = Long.MIN_VALUE;

	public CalendarState(int seasonLength) {
		this.now = new CalendarInstant(0, 1, seasonLength);
	}

	public CalendarState(CalendarInstant now, long lastWorldDay) {
		this.now = now;
		this.lastWorldDay = lastWorldDay;
	}

	public CalendarInstant now() {
		return now;
	}

	public long lastWorldDay() {
		return lastWorldDay;
	}

	/**
	 * Internal calendar: follow the world's day counter. Returns the number of days advanced.
	 */
	public int syncToWorldDay(long worldDay, int seasonLength, DayListener listener) {
		if (lastWorldDay == Long.MIN_VALUE) {
			lastWorldDay = worldDay;
			return 0;
		}
		if (worldDay <= lastWorldDay) {
			// time was set backwards (or same day): never go back
			lastWorldDay = worldDay;
			return 0;
		}
		int advanced = (int) Math.min(worldDay - lastWorldDay, 10_000);
		lastWorldDay = worldDay;
		advanceDays(advanced, seasonLength, listener);
		return advanced;
	}

	public void advanceDays(int days, int seasonLength, DayListener listener) {
		for (int i = 0; i < days; i++) {
			CalendarInstant before = now;
			now = now.plusDay(seasonLength);
			if (listener != null) {
				listener.onDay(before, now);
			}
		}
	}

	/**
	 * External calendar (Serene Seasons): align to the given season and day. The season index only
	 * moves forward; a change of season moves to the next matching season.
	 */
	public void alignTo(Season season, int day, int seasonLength, DayListener listener) {
		CalendarInstant before = now;
		long idx = now.seasonIndex();
		int forward = Math.floorMod(season.ordinal() - now.season().ordinal(), 4);
		idx += forward;
		CalendarInstant target = new CalendarInstant(idx, day, seasonLength);
		if (forward == 0 && day < now.day()) {
			// same season but earlier day: the external calendar was reset or reconfigured.
			// Keep our position rather than going backwards.
			target = new CalendarInstant(idx, now.day(), seasonLength);
		}
		now = target;
		if (listener != null && !before.equals(now)) {
			listener.onDay(before, now);
		}
	}

	@FunctionalInterface
	public interface DayListener {
		void onDay(CalendarInstant before, CalendarInstant after);
	}
}
