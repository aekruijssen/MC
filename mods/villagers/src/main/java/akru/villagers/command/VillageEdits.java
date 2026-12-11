package akru.villagers.command;

import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Project;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Customs;
import akru.villagers.village.society.Governance;
import akru.villagers.world.Edge;
import akru.villagers.world.Relation;
import akru.villagers.world.WorldSim;
import akru.villagers.world.WorldState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the ops' edit commands do to a village's data, kept apart from the commands so it can be
 * tested. Each returns the line to tell the op; bad requests throw {@link IllegalArgumentException}
 * with the message to show instead.
 */
public final class VillageEdits {
	public enum Op {
		SET, ADD, TAKE;

		double apply(double now, double amount) {
			return switch (this) {
				case SET -> amount;
				case ADD -> now + amount;
				case TAKE -> now - amount;
			};
		}
	}

	private VillageEdits() {
	}

	static String n(double x) {
		String one = String.format(Locale.ROOT, "%.1f", x);
		return one.endsWith(".0") ? one.substring(0, one.length() - 2).replace("-0", "0") : one;
	}

	static Economy needEconomy(@Nullable Economy e) {
		if (e == null) {
			throw new IllegalArgumentException("This village has no stores yet (its economy starts on its first day).");
		}
		return e;
	}

	// ------------------------------------------------------------------ stores

	public static String stock(@Nullable Economy e, Good g, Op op, double amount) {
		needEconomy(e);
		double before = e.stock(g);
		double after = Math.max(0, op.apply(before, amount));
		e.stock.put(g, after);
		return g.displayName() + ": " + n(before) + " → " + n(after) + ".";
	}

	/** Every good at once. */
	public static String stockAll(@Nullable Economy e, Op op, double amount) {
		needEconomy(e);
		for (Good g : Good.values()) {
			e.stock.put(g, Math.max(0, op.apply(e.stock(g), amount)));
		}
		return "Every good " + (op == Op.SET ? "set to " : op == Op.ADD ? "raised by " : "lowered by ") + n(amount) + ".";
	}

	/** Sets the food in store to last this many days at what the village eats, shared as it is now (or evenly). */
	public static String foodDays(@Nullable Economy e, double days) {
		needEconomy(e);
		double need = 0;
		for (Good g : Good.values()) {
			if (g.food()) {
				need += e.demand.getOrDefault(g, 0.0);
			}
		}
		if (need <= 0) {
			throw new IllegalArgumentException("The village hasn't eaten a day yet, so how much it needs isn't known; set foods with 'stock <good> set'.");
		}
		double target = need * days;
		double now = e.food();
		List<Good> foods = new ArrayList<>();
		for (Good g : Good.values()) {
			if (g.food()) {
				foods.add(g);
			}
		}
		for (Good g : foods) {
			double share = now > 0 ? e.stock(g) / now : 1.0 / foods.size();
			e.stock.put(g, target * share);
		}
		return "Food in store: " + n(target) + ", about " + n(e.foodDays()) + " days.";
	}

	public static String treasury(@Nullable Economy e, Op op, double amount) {
		needEconomy(e);
		double before = e.treasury;
		e.treasury = Math.max(0, op.apply(before, amount));
		return "Treasury: " + n(before) + " → " + n(e.treasury) + " emeralds.";
	}

	public static List<String> stores(@Nullable Economy e) {
		needEconomy(e);
		List<String> out = new ArrayList<>();
		out.add("Treasury: " + n(e.treasury) + " emeralds. Food for " + n(e.foodDays()) + " days.");
		for (Good g : Good.values()) {
			out.add(g.displayName() + ": " + n(e.stock(g)));
		}
		return out;
	}

	// ------------------------------------------------------------------ society

	public static String policy(Governance g, Governance.Policy p, float value) {
		float before = g.policy(p);
		g.setPolicy(p, value);
		return p.displayName() + ": " + n(before) + " → " + n(g.policy(p)) + ".";
	}

	/** @param value 0..1 */
	public static String value(Customs c, CultureValue v, float value) {
		float before = c.value(v);
		c.setValue(v, value);
		return v.displayName() + ": " + n(before * 100) + "% → " + n(c.value(v) * 100) + "%.";
	}

	// ------------------------------------------------------------------ projects

	public static String startProject(@Nullable Project current, BuildingKind kind, String today, java.util.function.Consumer<Project> set) {
		if (current != null) {
			throw new IllegalArgumentException("The village is already building a " + current.kind.displayName().toLowerCase()
					+ "; cancel it first.");
		}
		Project p = Project.of(kind, "on an op's orders", today);
		set.accept(p);
		return "The village set out to build a " + kind.displayName().toLowerCase() + ".";
	}

	/** Everything supplied and all but the last of the work done: it's built on the village's next day. */
	public static String finishProject(@Nullable Project p) {
		if (p == null) {
			throw new IllegalArgumentException("The village isn't building anything.");
		}
		p.needs.replaceAll((g, v) -> 0.0);
		p.emeralds = 0;
		p.work = p.workNeeded;
		return "The " + p.kind.displayName().toLowerCase() + " is ready; it goes up on the village's next day (try /villagers debug advance 1).";
	}

	public static String cancelProject(@Nullable Project p, @Nullable Economy e, Runnable clear) {
		if (p == null) {
			throw new IllegalArgumentException("The village isn't building anything.");
		}
		if (e != null) {
			p.refund(e);
		}
		clear.run();
		return "The " + p.kind.displayName().toLowerCase() + " was given up; what was gathered went back into the stores.";
	}

	// ------------------------------------------------------------------ players

	/**
	 * Moves a player's standing with the village to about {@code target} (-100..100), with a deed
	 * that makes up the difference. How people feel isn't changed, so it lands near, not exactly.
	 */
	public static String standing(akru.villagers.player.Standing s, long day, String date, double target, List<Float> feelings) {
		return standing(s, day, date, target, feelings, 0);
	}

	/** As above, where {@code extra} is added to the score on top of deeds and feelings (citizenship). */
	public static String standing(akru.villagers.player.Standing s, long day, String date, double target, List<Float> feelings, double extra) {
		double before = Math.max(-100, Math.min(100, akru.villagers.player.Reputation.score(s, day, feelings) + extra));
		double people = feelings.isEmpty() ? 0 : (1 - akru.villagers.player.Reputation.DEEDS_SHARE) * Math.min(1, feelings.size() / 5.0);
		double wanted = (Math.max(-100, Math.min(100, target)) - extra - akru.villagers.player.Reputation.score(s, day, feelings)) / (1 - people);
		s.add(date, day, "An op's command", (float) wanted, false);
		double after = Math.max(-100, Math.min(100, akru.villagers.player.Reputation.score(s, day, feelings) + extra));
		return s.name + ": " + akru.villagers.player.Reputation.Tier.of(before).displayName() + " (" + n(before) + ") → "
				+ akru.villagers.player.Reputation.Tier.of(after).displayName() + " (" + n(after) + ").";
	}

	public static List<String> requests(List<akru.villagers.player.Quest> quests) {
		List<String> out = new ArrayList<>();
		for (akru.villagers.player.Quest q : quests) {
			out.add("#" + q.id + " " + q.title + ": " + q.progress() + (q.complete() ? " (done)" : "") + ".");
		}
		if (out.isEmpty()) {
			out.add("No requests posted.");
		}
		return out;
	}

	// ------------------------------------------------------------------ relations

	public static String opinion(WorldState w, int a, int b, float value, String today) {
		Relation r = w.relationOrNew(a, b, today);
		float before = r.opinion;
		r.opinion = WorldSim.clamp(value, -100, 100);
		return "Opinion: " + n(before) + " → " + n(r.opinion) + ".";
	}

	public static String trust(WorldState w, int a, int b, float value, String today) {
		Relation r = w.relationOrNew(a, b, today);
		float before = r.trust;
		r.trust = WorldSim.clamp(value, 0, 100);
		return "Trust: " + n(before) + " → " + n(r.trust) + ".";
	}

	/** Peace, tension, embargo or raiding; war has its own command, since it brings allies and terms. */
	public static String status(WorldState w, int a, int b, Relation.Status s, String today) {
		if (s == Relation.Status.WAR) {
			throw new IllegalArgumentException("Use /villagers debug war <id> to start a war.");
		}
		Relation r = w.relationOrNew(a, b, today);
		if (r.status == Relation.Status.WAR) {
			throw new IllegalArgumentException("They're at war; end it with /villagers debug peace <id>.");
		}
		Relation.Status before = r.status;
		r.status = s;
		r.since = today;
		return before.displayName() + " → " + s.displayName() + ".";
	}

	public static String treaty(WorldState w, int a, int b, Relation.Treaty t, boolean add, String today) {
		Relation r = w.relationOrNew(a, b, today);
		if (add && r.fighting()) {
			throw new IllegalArgumentException("Not while they're fighting.");
		}
		boolean changed = add ? r.treaties.add(t) : r.treaties.remove(t);
		return t.displayName() + (changed ? (add ? " agreed." : " broken off.") : (add ? " was already in place." : " wasn't in place."));
	}

	public static String endTruce(WorldState w, int a, int b) {
		Relation r = w.relation(a, b);
		if (r == null || r.truceUntil < 0) {
			throw new IllegalArgumentException("There's no truce between them.");
		}
		r.truceUntil = -1;
		return "The truce is over.";
	}

	/** Both villages learn the way between them. */
	public static String know(WorldState w, int a, int b, String today) {
		Edge e = w.edge(a, b);
		if (e == null) {
			throw new IllegalArgumentException("They aren't within reach of each other (over " + n(WorldSim.MAX_LINK) + " blocks, or not both on the map yet).");
		}
		if (e.known) {
			return "They already know the way (" + e.route + ").";
		}
		e.known = true;
		e.discovered = today;
		e.how = "an op's command";
		w.regionsStale = true;
		return "They know the way now: " + n(e.distance) + " blocks " + e.route + ".";
	}

	public static List<String> describe(WorldState w, int a, int b) {
		List<String> out = new ArrayList<>();
		Edge e = w.edge(a, b);
		out.add(e == null ? "No way between them on the map." : "Way: " + n(e.distance) + " blocks " + e.route + (e.known ? "" : " (not known to them)"));
		Relation r = w.relation(a, b);
		if (r == null) {
			out.add("No dealings yet.");
			return out;
		}
		out.add(r.status.displayName() + ", opinion " + n(r.opinion) + ", trust " + n(r.trust) + ", traded " + n(r.traded) + ".");
		if (!r.treaties.isEmpty()) {
			out.add("Agreements: " + String.join(", ", r.treaties.stream().map(Relation.Treaty::displayName).toList()) + ".");
		}
		if (r.truceUntil >= 0) {
			out.add("Truce until day " + r.truceUntil + ".");
		}
		if (r.overlord != null) {
			out.add("Overlord: village #" + r.overlord + ".");
		}
		return out;
	}
}
