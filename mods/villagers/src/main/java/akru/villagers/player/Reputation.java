package akru.villagers.player;

import akru.villagers.world.Edge;
import akru.villagers.world.WorldState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A player's standing with a village: what it remembers them doing ({@link Standing}) together
 * with how its people feel about them. Also the weights of deeds, the tiers and what they mean,
 * and how word of a big deed travels to other villages. Pure.
 */
public final class Reputation {
	public enum Tier {
		HATED("Hated", -100), DISTRUSTED("Distrusted", -60), STRANGER("Stranger", -20), WELCOME("Welcome", 20), FRIEND("Friend", 45),
		HONOURED("Honoured", 75);

		private final String displayName;
		/** The lowest score in this tier. */
		public final double from;

		Tier(String displayName, double from) {
			this.displayName = displayName;
			this.from = from;
		}

		public String displayName() {
			return displayName;
		}

		public static Tier of(double score) {
			Tier t = HATED;
			for (Tier x : values()) {
				if (score >= x.from) {
					t = x;
				}
			}
			return t;
		}

		/** How prices change for this player (added to the price factor: above 0 dearer, below cheaper). */
		public double priceFactor() {
			return switch (this) {
				case HATED -> 0.3;
				case DISTRUSTED -> 0.15;
				case STRANGER -> 0;
				case WELCOME -> -0.03;
				case FRIEND -> -0.08;
				case HONOURED -> -0.15;
			};
		}

		/** Will anyone in the village trade with them at all? */
		public boolean trades() {
			return this != HATED;
		}

		/** Will the village give them its requests and letters? */
		public boolean trusted() {
			return ordinal() >= STRANGER.ordinal();
		}
	}

	// ------------------------------------------------------------------ deed weights

	public static final float KILLED_VILLAGER = -45;
	public static final float ATTACKED_VILLAGER = -6;
	public static final float TRADE = 0.3f;
	public static final float TRADE_DAILY_CAP = 3;
	public static final float GIFT = 0.6f;
	public static final float GIFT_DAILY_CAP = 2;
	public static final float HELPED_VILLAGER = 4;
	public static final float DEFENDED = 0.5f;
	public static final float DEFENDED_DAILY_CAP = 6;
	/** A whole request done is worth about this much, shared across its deliveries. */
	public static final float REQUEST_DONE = 12;
	public static final float LETTER_CARRIED = 8;

	/** How much what the village remembers counts, against how its people feel. */
	public static final double DEEDS_SHARE = 0.6;
	/** Deeds this big (either way) become news in other villages. */
	public static final float NEWSWORTHY = 10;
	/** Each village it passes through halves it; under this it's forgotten. */
	public static final float FORGOTTEN = 4;
	public static final int MAX_HOPS = 2;

	private Reputation() {
	}

	/**
	 * The overall standing, -100..100.
	 *
	 * @param feelings how villagers who know the player feel (affinity -100..100), or empty if none do
	 */
	public static double score(Standing s, long today, List<Float> feelings) {
		double deeds = s == null ? 0 : s.score(today);
		if (feelings.isEmpty()) {
			return deeds;
		}
		double avg = feelings.stream().mapToDouble(Float::doubleValue).average().orElse(0);
		// how people feel counts for up to 40%, once five or more of them know the player
		double people = (1 - DEEDS_SHARE) * Math.min(1, feelings.size() / 5.0);
		return Math.max(-100, Math.min(100, deeds * (1 - people) + avg * people));
	}

	// ------------------------------------------------------------------ word travels

	/** Word of a deed on its way to a village. */
	public static final class Word {
		public int village;
		public int from;
		public UUID player;
		public String name;
		public String text;
		public float weight;
		public long arrives;
		public int hops;
		public String date;

		public Word() {
		}
	}

	/**
	 * Word of a big deed sets out from the village where it happened to the villages that know the
	 * way there, arriving after the journey, at half weight.
	 */
	public static List<Word> spread(WorldState w, int origin, UUID player, String name, String text, float weight, long today, String date, int hops) {
		List<Word> out = new ArrayList<>();
		float carried = weight * 0.5f;
		if ((hops == 0 && Math.abs(weight) < NEWSWORTHY) || Math.abs(carried) < FORGOTTEN || hops >= MAX_HOPS) {
			return out;
		}
		for (Edge e : w.edgesOf(origin)) {
			if (!e.known || !e.passable) {
				continue;
			}
			Word x = new Word();
			x.village = e.a == origin ? e.b : e.a;
			x.from = origin;
			x.player = player;
			x.name = name;
			x.text = text;
			x.weight = carried;
			x.arrives = today + e.travelDays();
			x.hops = hops + 1;
			x.date = date;
			out.add(x);
		}
		return out;
	}

	/**
	 * Delivers the word that has arrived by today: each village hears it once (the first telling)
	 * and passes it on. Returns what arrived, for the caller to record; {@code pending} keeps the rest.
	 */
	public static List<Word> arrive(WorldState w, List<Word> pending, long today, String todayDate,
			java.util.function.BiPredicate<Integer, Word> heardAlready) {
		List<Word> arrived = new ArrayList<>();
		List<Word> onward = new ArrayList<>();
		Map<String, Boolean> seen = new HashMap<>();
		for (java.util.Iterator<Word> it = pending.iterator(); it.hasNext(); ) {
			Word x = it.next();
			if (x.arrives > today) {
				continue;
			}
			it.remove();
			String key = x.village + "|" + x.player + "|" + x.text;
			if (seen.putIfAbsent(key, true) != null || heardAlready.test(x.village, x)) {
				continue;
			}
			arrived.add(x);
			for (Word next : spread(w, x.village, x.player, x.name, x.text, x.weight, today, x.date, x.hops)) {
				if (next.village != x.from) {
					onward.add(next);
				}
			}
		}
		pending.addAll(onward);
		return arrived;
	}
}
