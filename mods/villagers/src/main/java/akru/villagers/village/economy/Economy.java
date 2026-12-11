package akru.villagers.village.economy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.TreeMap;

/**
 * A village's stores and money: the stockpile, the treasury (emeralds), today's prices and how well
 * needs were met, and ledgers for the season so far and the last one. Plain data, saved as JSON in
 * the village. The day's work is {@link EconomyDay}.
 */
public final class Economy {
	public static final Gson GSON = new GsonBuilder().create();

	public Map<Good, Double> stock = new TreeMap<>();
	public double treasury;
	/** Price index per good: 1 = normal, above 1 = scarce, below 1 = plentiful. */
	public Map<Good, Double> prices = new TreeMap<>();
	/** Share of yesterday's needs that were met, per good (1 = fully). */
	public Map<Good, Double> met = new TreeMap<>();
	/** Daily need per good, including what workshops use. */
	public Map<Good, Double> demand = new TreeMap<>();
	public Ledger today = new Ledger();
	public Ledger season = new Ledger();
	@Nullable
	public Ledger lastSeason;
	/** Seasons index of {@link #season}. */
	public long seasonIndex = -1;
	/** Day index the economy last ran on, so a day is never counted twice. */
	public long lastDay = -1;
	/** Date of the last shortage the chronicle noted, so it isn't noted every day. */
	@Nullable
	public String lastShortageNoted;

	public double stock(Good g) {
		return stock.getOrDefault(g, 0.0);
	}

	public void add(Good g, double amount) {
		stock.put(g, Math.max(0, stock(g) + amount));
	}

	/** Takes up to {@code amount}; returns how much was taken. */
	public double take(Good g, double amount) {
		double have = stock(g);
		double t = Math.min(have, Math.max(0, amount));
		stock.put(g, have - t);
		return t;
	}

	public double price(Good g) {
		return prices.getOrDefault(g, 1.0);
	}

	public double met(Good g) {
		return met.getOrDefault(g, 1.0);
	}

	public double food() {
		double f = 0;
		for (Good g : Good.values()) {
			if (g.food()) {
				f += stock(g);
			}
		}
		return f;
	}

	/** How many days the food in store would last at the current need. */
	public double foodDays() {
		double need = 0;
		for (Good g : Good.values()) {
			if (g.food()) {
				need += demand.getOrDefault(g, 0.0);
			}
		}
		return need <= 0 ? 99 : Math.min(999, food() / need);
	}

	public double daysOf(Good g) {
		double d = demand.getOrDefault(g, 0.0);
		return d <= 0 ? 999 : stock(g) / d;
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	public static Economy fromJson(String json) {
		Economy e = GSON.fromJson(json, Economy.class);
		if (e == null) {
			e = new Economy();
		}
		e.stock = clean(e.stock);
		e.prices = clean(e.prices);
		e.met = clean(e.met);
		e.demand = clean(e.demand);
		if (e.today == null) {
			e.today = new Ledger();
		}
		if (e.season == null) {
			e.season = new Ledger();
		}
		return e;
	}

	private static Map<Good, Double> clean(@Nullable Map<Good, Double> m) {
		Map<Good, Double> out = new TreeMap<>();
		if (m != null) {
			m.forEach((g, v) -> {
				if (g != null && v != null && Double.isFinite(v)) {
					out.put(g, v);
				}
			});
		}
		return out;
	}

	/** A starting stockpile for a village first seen: a few weeks of food and some of everything. */
	public static Economy starting(int people, double foodShareGrain) {
		Economy e = new Economy();
		double food = Math.max(1, people) * 20;
		e.add(Good.GRAIN, food * foodShareGrain);
		e.add(Good.PRODUCE, food * (1 - foodShareGrain) * 0.7);
		e.add(Good.MEAT, food * (1 - foodShareGrain) * 0.3);
		e.add(Good.WOOD, people * 6.0);
		e.add(Good.STONE, people * 3.0);
		e.add(Good.TOOLS, people * 0.4);
		e.add(Good.WOOL, people * 0.6);
		e.add(Good.LEATHER, people * 0.4);
		e.add(Good.HERBS, people * 0.5);
		e.treasury = people * 3.0;
		return e;
	}
}
