package akru.villagers.village.disaster;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.economy.Hardship;
import akru.villagers.village.environment.Hazard;
import akru.villagers.village.society.Laws;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * When disasters strike a village, what they take at once, how they weigh on its days while they
 * last, and what friendly neighbours send to help. Pure.
 */
public final class Disasters {
	private Disasters() {
	}

	/** No more than this many at once. */
	public static final int MAX_ACTIVE = 2;
	/** Neighbours who think this well of a village send help. */
	public static final double AID_OPINION = 20;
	/** How much a gift of aid raises opinion. */
	public static final float AID_GRATITUDE = 6;
	/** Days of their own need a helping neighbour keeps back. */
	public static final double AID_KEEP_DAYS = 15;
	/** Requests posted while a disaster lasts pay this much more. */
	public static final double RELIEF_MARKUP = 1.5;

	/** What makes a village likelier to suffer: its land's hazards, the season, crowding (0..1) and hunger (0..1). */
	public record Odds(Collection<Hazard> hazards, Season season, int seasonLength, double crowding, double hunger, double rate, Laws laws) {
		public Odds(Collection<Hazard> hazards, Season season, int seasonLength, double crowding, double hunger, double rate) {
			this(hazards, season, seasonLength, crowding, hunger, rate, Laws.NONE);
		}
	}

	/** The chance of {@code kind} striking today. */
	public static double chance(Disaster.Kind kind, Odds o) {
		if (kind.hazard != null && !o.hazards().contains(kind.hazard)) {
			return 0;
		}
		double p = kind.perYear * kind.season(o.season()) / (4.0 * Math.max(1, o.seasonLength())) * Math.max(0, o.rate());
		if (kind == Disaster.Kind.FIRE && o.hazards().contains(Hazard.WILDFIRE)) {
			p *= 2;
		}
		if (kind == Disaster.Kind.FIRE && o.laws() != null && o.laws().has(Laws.Effect.FIRE_CARE)) {
			p *= Laws.FIRE_CARE;
		}
		if (kind == Disaster.Kind.SICKNESS) {
			p *= 1 + Math.max(0, Math.min(1, o.crowding())) + 2 * Math.max(0, Math.min(1, o.hunger()));
		}
		return p;
	}

	/** Whether something strikes today; at most one, never one of a kind already under way. */
	@Nullable
	public static Disaster roll(List<Disaster> active, Odds o, long today, String date, Random random) {
		if (active.size() >= MAX_ACTIVE) {
			return null;
		}
		for (Disaster.Kind k : Disaster.Kind.values()) {
			if (active.stream().anyMatch(d -> d.kind == k)) {
				continue;
			}
			if (random.nextDouble() < chance(k, o)) {
				return start(k, today, date, random);
			}
		}
		return null;
	}

	public static Disaster start(Disaster.Kind k, long today, String date, Random random) {
		int days = k.minDays + random.nextInt(k.maxDays - k.minDays + 1);
		float severity = 0.3f + random.nextFloat() * 0.7f;
		return new Disaster(k, date, today, days, severity);
	}

	/** What a disaster does when it strikes: stores lost, and how shaken people are (need changes, negative). */
	public record Strike(Map<Good, Double> lost, float security, float comfort) {
		public double total() {
			return lost.values().stream().mapToDouble(Double::doubleValue).sum();
		}
	}

	public static Strike strike(Disaster d, Economy e) {
		Map<Good, Double> lost = new EnumMap<>(Good.class);
		float s = d.severity;
		switch (d.kind) {
			case FIRE -> {
				lose(e, lost, 0.1 + 0.3 * s, Good.WOOD, Good.PAPER, Good.WOOL, Good.LEATHER, Good.TOOLS, Good.GRAIN);
				return new Strike(lost, -15 * s, -20 * s);
			}
			case FLOOD -> {
				lose(e, lost, 0.15 + 0.35 * s, Good.GRAIN, Good.PRODUCE, Good.MEAT, Good.HERBS);
				return new Strike(lost, -10 * s, -15 * s);
			}
			case STORM -> {
				lose(e, lost, 0.1 + 0.2 * s, Good.FISH, Good.WOOD);
				return new Strike(lost, -10 * s, -8 * s);
			}
			case ROCKFALL -> {
				return new Strike(lost, -20 * s, -5 * s);
			}
			default -> {
				return new Strike(lost, -5 * s, -5 * s);
			}
		}
	}

	private static void lose(Economy e, Map<Good, Double> lost, double share, Good... goods) {
		for (Good g : goods) {
			double t = e.take(g, e.stock(g) * Math.min(1, share));
			if (t > 0.01) {
				lost.put(g, t);
			}
		}
	}

	/** How the disasters under way weigh on today's work and needs. */
	public static Hardship hardship(Collection<Disaster> active) {
		return hardship(active, Laws.NONE);
	}

	/** As above, eased by healers' and water laws. */
	public static Hardship hardship(Collection<Disaster> active, Laws laws) {
		Map<Good, Double> yield = new EnumMap<>(Good.class);
		double cold = 0;
		double sick = 0;
		for (Disaster d : active) {
			float s = d.severity;
			if ((d.kind == Disaster.Kind.SICKNESS && laws.has(Laws.Effect.HEALERS)) || (d.kind == Disaster.Kind.DROUGHT && laws.has(Laws.Effect.WATER))) {
				s *= (float) Laws.EASE;
			}
			switch (d.kind) {
				case DROUGHT -> {
					cut(yield, Good.GRAIN, 1 - 0.6 * s);
					cut(yield, Good.PRODUCE, 1 - 0.6 * s);
					cut(yield, Good.MEAT, 1 - 0.3 * s);
				}
				case HARSH_WINTER -> {
					cold += 0.5 * s;
					cut(yield, Good.GRAIN, 1 - 0.3 * s);
					cut(yield, Good.PRODUCE, 1 - 0.3 * s);
				}
				case FLOOD -> {
					cut(yield, Good.GRAIN, 1 - 0.3 * s);
					cut(yield, Good.PRODUCE, 1 - 0.3 * s);
				}
				case STORM -> cut(yield, Good.FISH, 1 - 0.8 * s);
				case SICKNESS -> sick = Math.max(sick, 0.4 * s);
				default -> {
				}
			}
		}
		return new Hardship(yield, cold, sick);
	}

	private static void cut(Map<Good, Double> yield, Good g, double f) {
		yield.merge(g, Math.max(0, f), (a, b) -> a * b);
	}

	/** The goods that help most after each kind of disaster. */
	public static List<Good> relief(Disaster.Kind k) {
		return switch (k) {
			case FIRE, STORM, ROCKFALL -> List.of(Good.WOOD, Good.TOOLS, Good.STONE);
			case SICKNESS -> List.of(Good.HERBS, Good.GRAIN);
			case HARSH_WINTER -> List.of(Good.WOOD, Good.GRAIN, Good.WOOL);
			default -> List.of(Good.GRAIN, Good.PRODUCE, Good.FISH);
		};
	}

	public record Aid(Good good, double amount) {
	}

	/**
	 * What a neighbour sends: a share of what it can spare of the goods that help, more the better it
	 * thinks of the village. Nothing unless it thinks well of it. Moves the goods.
	 */
	public static List<Aid> aid(Economy giver, Economy needy, Disaster d, double opinion) {
		List<Aid> out = new ArrayList<>();
		if (opinion < AID_OPINION) {
			return out;
		}
		double generosity = 0.15 + 0.25 * Math.min(1, (opinion - AID_OPINION) / (100 - AID_OPINION));
		for (Good g : relief(d.kind)) {
			double spare = giver.stock(g) - giver.demand.getOrDefault(g, 0.0) * AID_KEEP_DAYS;
			double give = Math.min(40, spare * generosity * (0.5 + d.severity));
			if (give >= 1) {
				giver.take(g, give);
				needy.add(g, give);
				out.add(new Aid(g, give));
			}
		}
		return out;
	}
}
