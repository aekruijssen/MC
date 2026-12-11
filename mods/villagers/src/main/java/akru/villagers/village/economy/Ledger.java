package akru.villagers.village.economy;

import java.util.Map;
import java.util.TreeMap;

/** Goods made, used, sold and bought over a period. */
public final class Ledger {
	public Map<Good, Double> produced = new TreeMap<>();
	public Map<Good, Double> consumed = new TreeMap<>();
	public Map<Good, Double> sold = new TreeMap<>();
	public Map<Good, Double> bought = new TreeMap<>();
	public Map<Good, Double> spoiled = new TreeMap<>();
	public double income;
	public double spent;
	public int days;

	public void add(Ledger day) {
		day.produced.forEach((g, v) -> produced.merge(g, v, Double::sum));
		day.consumed.forEach((g, v) -> consumed.merge(g, v, Double::sum));
		day.sold.forEach((g, v) -> sold.merge(g, v, Double::sum));
		day.bought.forEach((g, v) -> bought.merge(g, v, Double::sum));
		day.spoiled.forEach((g, v) -> spoiled.merge(g, v, Double::sum));
		income += day.income;
		spent += day.spent;
		days += day.days;
	}

	static void put(Map<Good, Double> m, Good g, double v) {
		if (v > 1e-9) {
			m.merge(g, v, Double::sum);
		}
	}
}
