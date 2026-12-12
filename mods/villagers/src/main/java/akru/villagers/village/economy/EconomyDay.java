package akru.villagers.village.economy;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.environment.EnvironmentProfile;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One day of a village's economy: people work, the stores feed and warm them, food spoils, surplus
 * is sold and shortages bought from passing traders, and prices follow what's left. Pure logic.
 */
public final class EconomyDay {
	/** Days of supply that count as "normal" for prices. */
	public static final double TARGET_DAYS = 15;
	public static final double FOOD_PER_ADULT = 1.0;

	/**
	 * One villager, as the economy sees them.
	 *
	 * @param work     0..1 how much they work (0 children, 0.5 teens and elders, 1 grown)
	 * @param appetite food per day relative to a grown villager
	 * @param skill    0..100 in their trade
	 * @param mood     0..100
	 */
	public record Person(String profession, float work, float appetite, float skill, float mood, boolean militia, boolean elder) {
	}

	/**
	 * @param taxes     Stores levy policy 0..100: how much the village keeps in reserve
	 * @param trade     Openness to trade 0..100: how much it buys and sells with outsiders
	 * @param defence   Defence policy 0..100
	 * @param festivals Festival spending 0..100
	 */
	public record Inputs(List<Person> people, EnvironmentProfile env, Season season, float taxes, float trade, float defence, float festivals,
			boolean festivalToday, boolean granary, boolean learning, boolean market, boolean dock, Hardship hardship) {
		public Inputs(List<Person> people, EnvironmentProfile env, Season season, float taxes, float trade, float defence, float festivals,
				boolean festivalToday, boolean granary, boolean learning, boolean market) {
			this(people, env, season, taxes, trade, defence, festivals, festivalToday, granary, learning, market, false);
		}

		public Inputs(List<Person> people, EnvironmentProfile env, Season season, float taxes, float trade, float defence, float festivals,
				boolean festivalToday, boolean granary, boolean learning, boolean market, boolean dock) {
			this(people, env, season, taxes, trade, defence, festivals, festivalToday, granary, learning, market, dock, Hardship.NONE);
		}
	}

	/** How much more fishermen land with a dock to work from. */
	public static final double DOCK_CATCH = 1.25;

	/**
	 * @param fed       0..1 share of the food people needed that the stores gave them
	 * @param warmth    0..1 share of the firewood homes needed (1 when none was needed)
	 * @param cold      0..1 how cold the season is here
	 * @param shortages goods whose need was less than half met
	 */
	public record Result(double fed, double warmth, float cold, List<Good> shortages, List<Good> foodsEaten) {
	}

	private EconomyDay() {
	}

	public static Result run(Economy e, Inputs in) {
		Ledger day = new Ledger();
		day.days = 1;
		EnvironmentProfile env = in.env();
		Hardship hard = in.hardship() == null ? Hardship.NONE : in.hardship();
		float cold = (float) Math.min(1, env.climate.cold(in.season()) + hard.cold());
		int pop = in.people().size();

		// what people will need today (inputs for workshops are added as they work)
		Map<Good, Double> need = new EnumMap<>(Good.class);
		double food = 0;
		int toolUsers = 0;
		int adults = 0;
		int militia = 0;
		int elders = 0;
		for (Person p : in.people()) {
			food += FOOD_PER_ADULT * p.appetite();
			if (p.work() > 0 && Trades.of(p.profession()).tools()) {
				toolUsers++;
			}
			adults += p.work() >= 1 ? 1 : 0;
			militia += p.militia() ? 1 : 0;
			elders += p.elder() ? 1 : 0;
		}
		if (in.festivalToday()) {
			food += pop * 0.4 * (in.festivals() / 100.0);
		}
		need.put(Good.WOOD, pop * 0.3 * cold);
		need.put(Good.TOOLS, toolUsers * 0.02);
		need.put(Good.ARMS, adults * 0.004 + militia * 0.02 * (0.5 + in.defence() / 100.0));
		need.put(Good.WOOL, pop * 0.02 * (0.5 + cold));
		need.put(Good.LEATHER, pop * 0.015 * (0.5 + cold));
		need.put(Good.HERBS, (pop * 0.01 + elders * 0.03) * (1 + 3 * hard.sick()));
		need.put(Good.PAPER, in.learning() ? 0.1 + pop * 0.005 : pop * 0.002);

		// --- work ---
		double toolFactor = 0.75 + 0.25 * e.met(Good.TOOLS);
		Map<Good, Double> workshopNeed = new EnumMap<>(Good.class);
		for (Person p : in.people()) {
			if (p.work() <= 0) {
				continue;
			}
			Trades.Trade trade = Trades.of(p.profession());
			double effort = p.work() * (0.6 + Math.min(100, p.skill()) / 100.0 * 0.9) * (0.7 + p.mood() / 100.0 * 0.5)
					* (trade.tools() ? toolFactor : 1.0) * (1 - hard.sick());
			if (trade == Trades.LABOUR) {
				labour(e, day, env, in.season(), effort, need, hard);
				continue;
			}
			double f = 1;
			for (Trades.Input i : trade.inputs()) {
				double want = 0;
				for (Trades.Output o : trade.outputs()) {
					want += o.rate() * effort * i.perUnit();
				}
				workshopNeed.merge(i.good(), want, Double::sum);
				f = Math.min(f, want <= 0 ? 1 : e.stock(i.good()) / want);
			}
			f = Math.max(0, Math.min(1, f));
			for (Trades.Input i : trade.inputs()) {
				double used = 0;
				for (Trades.Output o : trade.outputs()) {
					used += o.rate() * effort * i.perUnit() * f;
				}
				Ledger.put(day.consumed, i.good(), e.take(i.good(), used));
			}
			for (Trades.Output o : trade.outputs()) {
				double made = o.rate() * effort * f * (Trades.raw(o.good()) ? env.yield(o.good(), in.season()) * hard.yield(o.good()) : 1.0)
						* (in.dock() && o.good() == Good.FISH ? DOCK_CATCH : 1.0);
				e.add(o.good(), made);
				Ledger.put(day.produced, o.good(), made);
			}
		}

		// --- eating: share the food out across what's in store, so people eat a mix ---
		double available = e.food();
		double eaten = Math.min(available, food);
		List<Good> foodsEaten = new ArrayList<>();
		for (Good g : Good.values()) {
			if (!g.food()) {
				continue;
			}
			double share = available <= 0 ? 0 : e.stock(g) / available;
			double t = e.take(g, eaten * share);
			Ledger.put(day.consumed, g, t);
			if (t > 0.05 * Math.max(1, pop)) {
				foodsEaten.add(g);
			}
			// demand for each food: an even share of the need, for prices
			need.put(g, food / 4.0);
		}
		double fed = food <= 0 ? 1 : eaten / food;

		// --- other needs ---
		List<Good> shortages = new ArrayList<>();
		Map<Good, Double> met = new EnumMap<>(Good.class);
		for (Map.Entry<Good, Double> n : need.entrySet()) {
			Good g = n.getKey();
			if (g.food()) {
				met.put(g, fed);
				continue;
			}
			double want = n.getValue();
			double got = e.take(g, want);
			Ledger.put(day.consumed, g, got);
			double m = want <= 1e-9 ? 1 : got / want;
			met.put(g, m);
			if (m < 0.5 && want > 0.01) {
				shortages.add(g);
			}
		}
		if (fed < 0.5) {
			shortages.add(0, Good.GRAIN);
		}
		double warmth = need.get(Good.WOOD) <= 1e-9 ? 1 : met.get(Good.WOOD);

		// --- spoilage ---
		for (Good g : Good.values()) {
			if (g.spoilage() > 0) {
				double lost = e.stock(g) * g.spoilage() * (in.granary() && g.food() ? 0.5 : 1.0);
				Ledger.put(day.spoiled, g, e.take(g, lost));
			}
		}

		// --- trade with outsiders: sell surplus, buy what's short ---
		Map<Good, Double> demand = new EnumMap<>(Good.class);
		for (Good g : Good.values()) {
			demand.put(g, need.getOrDefault(g, 0.0) + workshopNeed.getOrDefault(g, 0.0));
		}
		double openness = in.trade() / 100.0 * (in.market() ? 1.25 : 1.0);
		double reserveDays = 10 + 30 * in.taxes() / 100.0;
		for (Good g : Good.values()) {
			double d = demand.get(g);
			double reserve = d > 0 ? d * reserveDays : 10 + pop;
			double surplus = e.stock(g) - reserve;
			if (surplus > 0) {
				double sell = surplus * 0.12 * openness;
				double got = e.take(g, sell);
				double income = got * g.basePrice() * 0.8 * Math.max(0.4, price(e, g, d));
				e.treasury += income;
				day.income += income;
				Ledger.put(day.sold, g, got);
			} else if (d > 0 && e.stock(g) < d * 3 && e.treasury > 0.01 && openness > 0) {
				double want = (d * 6 - e.stock(g)) * Math.min(1, openness);
				double unit = g.basePrice() * 1.3;
				double buy = Math.min(want, e.treasury * 0.5 / unit);
				if (buy > 1e-6) {
					e.add(g, buy);
					e.treasury -= buy * unit;
					day.spent += buy * unit;
					Ledger.put(day.bought, g, buy);
				}
			}
		}

		// --- prices and bookkeeping ---
		e.demand.clear();
		e.prices.clear();
		e.met.clear();
		for (Good g : Good.values()) {
			double d = demand.get(g);
			e.demand.put(g, round(d));
			e.prices.put(g, round(price(e, g, d)));
			e.met.put(g, round(met.getOrDefault(g, 1.0)));
		}
		e.today = day;
		e.season.add(day);
		return new Result(fed, warmth, cold, shortages, foodsEaten);
	}

	/** General labour splits between wood, stone and ore by what the land offers and what's needed. */
	private static void labour(Economy e, Ledger day, EnvironmentProfile env, Season season, double effort, Map<Good, Double> need, Hardship hard) {
		double woodPull = env.abundance(Good.WOOD) * (1 + need.getOrDefault(Good.WOOD, 0.0) * 2 + (e.daysOf(Good.WOOD) < 10 ? 1 : 0));
		double stonePull = env.abundance(Good.STONE) * 0.6;
		double orePull = env.abundance(Good.ORE) * 0.8;
		double foodDays = e.foodDays();
		double gardenPull = foodDays < 5 ? 4 : foodDays < 15 ? 1.5 : 0.2;
		double total = woodPull + stonePull + orePull + gardenPull;
		if (total <= 0) {
			return;
		}
		double[] pulls = {woodPull, stonePull, orePull, gardenPull};
		Good[] goods = {Good.WOOD, Good.STONE, Good.ORE, Good.PRODUCE};
		for (int i = 0; i < goods.length; i++) {
			double made = Trades.LABOUR_RATE * effort * pulls[i] / total * env.yield(goods[i], season) * hard.yield(goods[i]) * (goods[i] == Good.ORE ? 0.4 : 1.0);
			e.add(goods[i], made);
			Ledger.put(day.produced, goods[i], made);
		}
	}

	/** Scarce goods cost more, plentiful ones less: from days of supply against a normal fortnight. */
	public static double price(Economy e, Good g, double dailyDemand) {
		if (dailyDemand <= 1e-9) {
			return e.stock(g) > 0 ? 0.6 : 1.0;
		}
		double days = e.stock(g) / dailyDemand;
		return Math.max(0.4, Math.min(3.0, Math.sqrt(TARGET_DAYS / Math.max(0.25, days))));
	}

	private static double round(double v) {
		return Math.round(v * 1000) / 1000.0;
	}
}
