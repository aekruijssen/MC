package akru.villagers.player;

import java.util.ArrayList;
import java.util.List;

/**
 * What one village remembers about one player: the things they did there (or that the village
 * heard of), each with a weight that fades over time. Pure; saved with the village as JSON.
 */
public final class Standing {
	/** One remembered deed. Small everyday ones (trades, gifts) are merged per day up to a cap. */
	public static final class Deed {
		public String date;
		public long day;
		public String text;
		public float weight;
		/** Heard from elsewhere, not seen here. */
		public boolean heard;

		public Deed() {
		}

		public Deed(String date, long day, String text, float weight, boolean heard) {
			this.date = date;
			this.day = day;
			this.text = text;
			this.weight = weight;
			this.heard = heard;
		}
	}

	public static final int MAX_DEEDS = 60;
	/** Deeds lose half their weight in this many days. */
	public static final double HALF_LIFE_DAYS = 720;

	public String name = "";
	public List<Deed> deeds = new ArrayList<>();
	/** Days the player has been seen in the village, and the last of them. */
	public int days;
	public long lastDay = -1;
	/** Told they could ask to become a citizen. */
	public boolean offered;

	/** Counts today as a day lived here (once). Returns true if it's a new day. */
	public boolean seen(long day) {
		if (day == lastDay) {
			return false;
		}
		lastDay = day;
		days++;
		return true;
	}

	public Standing() {
	}

	public Standing(String name) {
		this.name = name;
	}

	/** Remembers a deed. */
	public Deed add(String date, long day, String text, float weight, boolean heard) {
		Deed d = new Deed(date, day, text, weight, heard);
		deeds.add(d);
		trim(day);
		return d;
	}

	/**
	 * Adds to today's deed of this kind (same text), up to {@code cap} in all for the day, or starts
	 * one. Returns how much was actually added.
	 */
	public float addMerged(String date, long day, String text, float delta, float cap) {
		for (int i = deeds.size() - 1; i >= 0; i--) {
			Deed d = deeds.get(i);
			if (d.day != day) {
				break;
			}
			if (d.text.equals(text) && !d.heard) {
				float before = d.weight;
				d.weight = clampToCap(before + delta, cap);
				return d.weight - before;
			}
		}
		float w = clampToCap(delta, cap);
		add(date, day, text, w, false);
		return w;
	}

	private static float clampToCap(float v, float cap) {
		return cap >= 0 ? Math.min(cap, v) : Math.max(cap, v);
	}

	/** Did they already do this today (same text)? */
	public boolean doneToday(String text, long day) {
		return deeds.stream().anyMatch(d -> d.day == day && d.text.equals(text));
	}

	/** The remembered deeds' weight now, faded with time, -100..100. */
	public double score(long today) {
		double s = 0;
		for (Deed d : deeds) {
			s += d.weight * fade(today - d.day);
		}
		return Math.max(-100, Math.min(100, s));
	}

	static double fade(long ageDays) {
		return Math.pow(0.5, Math.max(0, ageDays) / HALF_LIFE_DAYS);
	}

	/** Keeps the list short: when it's full, the deed that matters least now goes first. */
	void trim(long today) {
		while (deeds.size() > MAX_DEEDS) {
			Deed least = null;
			double leastW = Double.MAX_VALUE;
			for (Deed d : deeds) {
				double w = Math.abs(d.weight * fade(today - d.day));
				if (w < leastW) {
					leastW = w;
					least = d;
				}
			}
			deeds.remove(least);
		}
	}

	/** The deeds that matter most now, most recent first among equals. */
	public List<Deed> notable(long today, int n) {
		List<Deed> out = new ArrayList<>(deeds);
		out.sort((a, b) -> {
			int c = Double.compare(Math.abs(b.weight * fade(today - b.day)), Math.abs(a.weight * fade(today - a.day)));
			return c != 0 ? c : Long.compare(b.day, a.day);
		});
		return out.subList(0, Math.min(n, out.size()));
	}
}
