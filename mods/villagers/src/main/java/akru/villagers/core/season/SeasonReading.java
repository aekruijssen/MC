package akru.villagers.core.season;

import akru.villagers.core.calendar.Season;

/** The season state as reported by an external seasons mod. */
public record SeasonReading(Season season, int dayOfSeason, int seasonLengthDays) {
}
