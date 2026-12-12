package akru.villagers.world;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The world's day: goods move along trade routes, news travels, villages learn of each other, weigh
 * each other up and make (or break) agreements, and cultures blend through contact or drift apart in
 * isolation. Pure: it works on a {@link WorldState} and {@link Site}s, so the same code runs in the
 * game and in the headless world harness.
 */
public final class WorldSim {
	/** Villages this close know each other from the start. */
	public static final double NEIGHBOURS = 400;
	/** Edges are only made between villages this close. */
	public static final double MAX_LINK = 2000;
	public static final int WEEK = 7;
	/** Weekly chance (before the way's difficulty) that explorers find a village nobody told them of. */
	public static final double EXPLORE = 0.01;
	/** A way this hard makes a trade agreement half as likely. */
	public static final double TRADE_COST = 1000;
	/** Emeralds' worth of trade a season that counts as full contact between two cultures. */
	public static final double FULL_CONTACT_TRADE = 40;
	public static final int SEASON = 30;

	private WorldSim() {
	}

	public static void day(WorldState w, Map<Integer, Site> sites, String today, long day, Random r) {
		day(w, sites, today, day, r, Conflict.Intensity.CONQUEST, WorldEvents.NONE);
	}

	public static void day(WorldState w, Map<Integer, Site> sites, String today, long day, Random r, Conflict.Intensity intensity, WorldEvents ev) {
		if (w.lastDay == day) {
			return;
		}
		w.lastDay = day;
		if (w.regionsStale) {
			Regions.update(w, sites, today);
		}
		trade(w, sites, today, ev);
		News.spread(w, sites, day, today);
		if (day % WEEK == 0) {
			discover(w, sites, today, r);
			diplomacy(w, sites, today, day, r, intensity, ev);
		}
		if (day % SEASON == 0) {
			culture(w, sites, r);
			tribute(w, sites, today);
			Kingdoms.season(w, sites, today, r);
			for (Relation rel : w.relations) {
				rel.fade(0.85f);
				rel.tradedThisSeason = 0;
			}
		}
	}

	// ------------------------------------------------------------------ discovery

	/** A new village on the map: ways to every village within reach, and its near neighbours know it at once. */
	public static void addNode(WorldState w, WorldState.Node n, String today, java.util.function.BiConsumer<WorldState.Node, Edge> survey) {
		w.nodes.put(n.village, n);
		for (WorldState.Node o : w.nodes.values()) {
			if (o == n || !o.dimension.equals(n.dimension)) {
				continue;
			}
			double d = Math.hypot(o.x - n.x, o.z - n.z);
			if (d > MAX_LINK || w.edge(n.village, o.village) != null) {
				continue;
			}
			Edge e = new Edge();
			e.a = Math.min(n.village, o.village);
			e.b = Math.max(n.village, o.village);
			e.distance = d;
			survey.accept(o, e);
			if (d <= NEIGHBOURS && e.passable) {
				e.known = true;
				e.discovered = today;
				e.how = "neighbours";
			} else if (w.relation(e.a, e.b) != null) {
				e.known = true; // they had dealings before (a loaded state file)
				e.discovered = today;
				e.how = "remembered";
			}
			w.edges.add(e);
		}
		w.regionsStale = true;
	}

	/**
	 * A village has built a dock: its voyages get cheaper, and places it was cut off from by the sea
	 * can now be reached by boat if they have boats too. Only counts once.
	 *
	 * @return how many routes changed
	 */
	public static int harbour(WorldState w, int village) {
		WorldState.Node n = w.nodes.get(village);
		if (n == null || n.harbour) {
			return 0;
		}
		n.harbour = true;
		int changed = 0;
		for (Edge e : w.edges) {
			if (e.a != village && e.b != village) {
				continue;
			}
			WorldState.Node o = w.nodes.get(e.a == village ? e.b : e.a);
			if (o == null) {
				continue;
			}
			int harbours = 1 + (o.harbour ? 1 : 0);
			double sea = Math.round(TravelCost.sea(e.distance, harbours));
			if ("by sea".equals(e.route) || (o.boats() && (!e.passable || sea < e.cost))) {
				e.cost = sea;
				e.passable = true;
				e.route = "by sea";
				changed++;
			}
		}
		w.regionsStale = true;
		return changed;
	}

	/** Word gets around: villages learn of their partners' neighbours. */
	static void discover(WorldState w, Map<Integer, Site> sites, String today, Random r) {
		List<Edge> found = new ArrayList<>();
		for (Edge e : w.edges) {
			if (!e.known || !e.passable) {
				continue;
			}
			Relation rel = w.relation(e.a, e.b);
			double chance = 0.04 * (rel != null && rel.has(Relation.Treaty.TRADE) ? 3 : 1) / (1 + e.cost / 1000);
			// word of a place is likelier to travel the easier it is to get there
			for (int[] pair : new int[][]{{e.a, e.b}, {e.b, e.a}}) {
				int learner = pair[0];
				int via = pair[1];
				for (Edge f : w.edgesOf(via)) {
					int far = f.other(via);
					if (far == learner || !f.known) {
						continue;
					}
					Edge g = w.edge(learner, far);
					if (g != null && !g.known && g.passable && !found.contains(g) && r.nextDouble() < chance / (1 + g.cost / 1000)) {
						g.known = true;
						g.discovered = today;
						g.how = "through " + name(sites, via);
						found.add(g);
					}
				}
			}
		}
		// explorers: rare, and rarer the harder the way, but they cross mountains nobody else does
		for (Edge e : w.edges) {
			if (e.known || !e.passable || found.contains(e)) {
				continue;
			}
			Site x = sites.get(e.a);
			Site y = sites.get(e.b);
			double curiosity = (x == null ? 0.5 : x.value(CultureValue.KNOWLEDGE)) + (y == null ? 0.5 : y.value(CultureValue.KNOWLEDGE));
			if (r.nextDouble() < EXPLORE * curiosity / (1 + e.cost / 500)) {
				e.known = true;
				e.discovered = today;
				e.how = "explorers";
				found.add(e);
				w.addChronicle(today + "  Explorers found the way between " + name(sites, e.a) + " and " + name(sites, e.b) + " (" + e.route + ").");
			}
		}
		if (!found.isEmpty()) {
			w.regionsStale = true;
		}
		for (Edge g : found) {
			say(sites, g.a, today, "Word came of " + name(sites, g.b) + ", " + Math.round(g.distance) + " blocks away " + g.route + " (" + g.how + ").");
			say(sites, g.b, today, "Word came of " + name(sites, g.a) + ", " + Math.round(g.distance) + " blocks away " + g.route + " (" + g.how + ").");
		}
	}

	/** A traveller (usually a player) went from one village to the other: now they know of each other. */
	public static boolean travelled(WorldState w, Map<Integer, Site> sites, int from, int to, String today) {
		Edge e = w.edge(from, to);
		if (e == null || e.known) {
			return false;
		}
		e.known = true;
		e.discovered = today;
		e.how = "a traveller";
		say(sites, from, today, "A traveller brought word of " + name(sites, to) + ".");
		say(sites, to, today, "A traveller brought word of " + name(sites, from) + ".");
		return true;
	}

	// ------------------------------------------------------------------ diplomacy

	/** How much two villages could gain from trade: goods one has plenty of that the other lacks, both ways. */
	public static int complementarity(Site x, Site y) {
		if (x.economy == null || y.economy == null) {
			return 0;
		}
		int n = 0;
		for (Good g : Good.values()) {
			double px = x.economy.price(g);
			double py = y.economy.price(g);
			if ((px < 0.9 && py > 1.15) || (py < 0.9 && px > 1.15)) {
				n++;
			}
		}
		return n;
	}

	/** Goods both are short of: they compete for them. */
	static int competition(Site x, Site y) {
		if (x.economy == null || y.economy == null) {
			return 0;
		}
		int n = 0;
		for (Good g : Good.values()) {
			if (x.economy.price(g) > 1.5 && y.economy.price(g) > 1.5) {
				n++;
			}
		}
		return n;
	}

	/** Where opinion settles, given who they are and what's between them. */
	public static float baseline(Site x, Site y, Relation rel) {
		float b = Site.similarity(x, y) * 25;
		if (!x.culture.isEmpty() && x.culture.equals(y.culture)) {
			b += 10;
		}
		if (x.faith != null && y.faith != null) {
			b += x.faith.equals(y.faith) ? 10 : -5;
		}
		b += (float) Math.min(20, rel.traded / 25);
		b += rel.memoryEffect();
		b += ((x.customs.outsiders + y.customs.outsiders) / 2 - 0.5f) * 20;
		b -= competition(x, y) * 4;
		if (rel.has(Relation.Treaty.ALLIANCE)) {
			b += 15;
		}
		if (rel.has(Relation.Treaty.TRADE)) {
			b += 5;
		}
		if (rel.has(Relation.Treaty.MARRIAGE)) {
			b += 8;
		}
		if (rel.overlord != null) {
			b -= 10; // the vassal resents it, the overlord looks down on it
		}
		return Math.max(-100, Math.min(100, b));
	}

	static void diplomacy(WorldState w, Map<Integer, Site> sites, String today, Random r) {
		diplomacy(w, sites, today, w.lastDay, r, Conflict.Intensity.CONQUEST, WorldEvents.NONE);
	}

	static void diplomacy(WorldState w, Map<Integer, Site> sites, String today, long day, Random r, Conflict.Intensity intensity, WorldEvents ev) {
		for (Edge e : w.edges) {
			if (!e.known) {
				continue;
			}
			Site x = sites.get(e.a);
			Site y = sites.get(e.b);
			if (x == null || y == null) {
				continue;
			}
			Relation rel = w.relationOrNew(e.a, e.b, today);
			float base = baseline(x, y, rel);
			rel.opinion = clamp(rel.opinion + (base - rel.opinion) * 0.08f + (float) r.nextGaussian() * 2, -100, 100);
			float trustTarget = (rel.opinion + 100) / 2;
			rel.trust = clamp(rel.trust + (trustTarget - rel.trust) * 0.03f + (rel.has(Relation.Treaty.TRADE) ? 0.5f : 0), 0, 100);
			if (!Conflict.week(w, sites, rel, e, x, y, today, day, r, intensity, ev)) {
				act(w, rel, e, r.nextBoolean() ? x : y, r.nextBoolean() ? x : y, today, r, ev);
			}
		}
	}

	/** One village (the initiator) considers what to do about the other. */
	static void act(WorldState w, Relation rel, Edge e, Site me, Site maybeThem, String today, Random r) {
		act(w, rel, e, me, maybeThem, today, r, WorldEvents.NONE);
	}

	static void act(WorldState w, Relation rel, Edge e, Site me, Site maybeThem, String today, Random r, WorldEvents ev) {
		Site them = me == maybeThem ? null : maybeThem;
		if (them == null) {
			return;
		}
		boolean war = rel.status == Relation.Status.WAR || rel.status == Relation.Status.SKIRMISHES;
		if (war) {
			return; // fighting is handled by the conflict rules
		}
		// moods of the relationship
		if (rel.opinion < -30 && rel.status == Relation.Status.PEACE) {
			rel.status = Relation.Status.TENSION;
			both(me, them, today, "Relations with %s grew tense.");
		} else if (rel.opinion > -10 && (rel.status == Relation.Status.TENSION || rel.status == Relation.Status.EMBARGO)) {
			rel.status = Relation.Status.PEACE;
			both(me, them, today, "Relations with %s thawed.");
			rel.remember(today, "Relations thawed", 0.1f);
		}
		// breaking things off
		if (rel.has(Relation.Treaty.TRADE) && rel.opinion < -35) {
			rel.treaties.remove(Relation.Treaty.TRADE);
			rel.status = Relation.Status.EMBARGO;
			rel.remember(today, me.name + " stopped all trade with " + them.name, -0.3f);
			both(me, them, today, "Trade with %s was stopped: an embargo.");
			w.addChronicle(today + "  " + me.name + " put an embargo on " + them.name + ".");
			return;
		}
		if (rel.has(Relation.Treaty.ALLIANCE) && rel.opinion < 20) {
			rel.treaties.remove(Relation.Treaty.ALLIANCE);
			rel.treaties.remove(Relation.Treaty.MARRIAGE);
			rel.remember(today, me.name + " broke the alliance", -0.4f);
			both(me, them, today, "The alliance with %s was broken.");
			w.addChronicle(today + "  The alliance between " + me.name + " and " + them.name + " was broken.");
			return;
		}
		// insults from hot-tempered leaders
		if (rel.opinion < -10 && me.temper > 0.2f && r.nextDouble() < 0.04 * me.temper) {
			rel.opinion = clamp(rel.opinion - 8, -100, 100);
			rel.remember(today, (me.leader != null ? me.leader + " of " : "") + me.name + " insulted " + them.name, -0.3f);
			both(me, them, today, "Insults were traded with %s.");
			return;
		}
		if (rel.status != Relation.Status.PEACE) {
			return;
		}
		// warmer dealings
		if (rel.opinion < 70 && r.nextDouble() < 0.03 * (1 + me.warmth)) {
			rel.opinion = clamp(rel.opinion + 4, -100, 100);
			rel.remember(today, me.name + " sent envoys with gifts", 0.15f);
			if (me.economy != null && me.economy.treasury >= 2) {
				me.economy.treasury -= 2;
				if (them.economy != null) {
					them.economy.treasury += 2;
				}
			}
			me.chronicle.accept(today + "  Envoys went to " + them.name + " with gifts.");
			them.chronicle.accept(today + "  Envoys came from " + me.name + " with gifts.");
			return;
		}
		if (!rel.has(Relation.Treaty.TRADE) && e.passable && rel.opinion > 5 && rel.trust > 25 && complementarity(me, them) >= 1
				&& r.nextDouble() < 0.25 / (1 + e.cost / TRADE_COST)) {
			rel.treaties.add(Relation.Treaty.TRADE);
			rel.remember(today, "A trade agreement was made", 0.2f);
			both(me, them, today, "A trade agreement was made with %s.");
			w.addChronicle(today + "  " + me.name + " and " + them.name + " agreed to trade (" + e.route + ").");
			return;
		}
		if (!rel.has(Relation.Treaty.NON_AGGRESSION) && rel.opinion > 30 && r.nextDouble() < 0.05) {
			rel.treaties.add(Relation.Treaty.NON_AGGRESSION);
			rel.remember(today, "They swore not to make war on each other", 0.15f);
			both(me, them, today, "A pact of peace was sworn with %s.");
			return;
		}
		if (!rel.has(Relation.Treaty.ALLIANCE) && rel.opinion > 55 && rel.trust > 55 && r.nextDouble() < 0.04 * (1 + me.value(CultureValue.MARTIAL))) {
			rel.treaties.add(Relation.Treaty.ALLIANCE);
			rel.remember(today, "They became allies", 0.4f);
			both(me, them, today, "An alliance was made with %s.");
			w.addChronicle(today + "  " + me.name + " and " + them.name + " became allies.");
			return;
		}
		if (rel.has(Relation.Treaty.ALLIANCE) && !rel.has(Relation.Treaty.MARRIAGE) && r.nextDouble() < 0.02) {
			rel.treaties.add(Relation.Treaty.MARRIAGE);
			rel.remember(today, "Their leading families were joined by marriage", 0.3f);
			both(me, them, today, "A marriage joined our leading family with one of %s.");
			w.addChronicle(today + "  A marriage joined the leading families of " + me.name + " and " + them.name + ".");
			ev.marriage(me, them, today);
		}
	}

	// ------------------------------------------------------------------ trade

	/** Goods flow along trade routes from where they're plentiful to where they're scarce, and money flows back. */
	/** Each season vassals pay a tenth of their treasury to their overlords. */
	static void tribute(WorldState w, Map<Integer, Site> sites, String today) {
		for (Relation rel : w.relations) {
			Integer v = rel.vassal();
			if (v == null) {
				continue;
			}
			Site vassal = sites.get(v);
			Site lord = sites.get(rel.overlord);
			if (vassal != null && lord != null && vassal.economy != null && vassal.economy.treasury > 1) {
				double coins = vassal.economy.treasury * 0.1;
				Conflict.pay(vassal, lord, 0.1);
				vassal.chronicle.accept(today + "  We paid " + Math.round(coins) + " emeralds in tribute to " + lord.name + ".");
				lord.chronicle.accept(today + "  " + vassal.name + " paid " + Math.round(coins) + " emeralds in tribute.");
				rel.remember(today, vassal.name + " paid tribute", -0.03f);
			}
		}
	}

	static void trade(WorldState w, Map<Integer, Site> sites, String today) {
		trade(w, sites, today, WorldEvents.NONE);
	}

	static void trade(WorldState w, Map<Integer, Site> sites, String today, WorldEvents ev) {
		for (Relation rel : w.relations) {
			if (!rel.has(Relation.Treaty.TRADE) || rel.status != Relation.Status.PEACE) {
				continue;
			}
			Edge e = w.edge(rel.a, rel.b);
			Site x = sites.get(rel.a);
			Site y = sites.get(rel.b);
			if (e == null || !e.passable || !e.known || x == null || y == null || x.economy == null || y.economy == null) {
				continue;
			}
			double capacity = 24 / (1 + e.cost / 500);
			double there = flow(x.economy, y.economy, capacity);
			double back = flow(y.economy, x.economy, capacity);
			if (there > 0) {
				ev.trade(x, y, there, rel);
			}
			if (back > 0) {
				ev.trade(y, x, back, rel);
			}
			double value = there + back;
			rel.traded += value;
			rel.tradedThisSeason += value;
		}
	}

	/**
	 * Moves goods one way along a route. Returns the emeralds' worth moved.
	 *
	 * @param capacity units a day the route can carry (split across goods)
	 */
	public static double flow(Economy from, Economy to, double capacity) {
		double worth = 0;
		double left = capacity;
		for (Good g : Good.values()) {
			if (left <= 0) {
				break;
			}
			double pf = from.price(g);
			double pt = to.price(g);
			if (pt < pf * 1.25 || pt < 1.05) {
				continue;
			}
			double dFrom = from.demand.getOrDefault(g, 0.0);
			double spare = from.stock(g) - dFrom * 20;
			if (spare <= 0.5) {
				continue;
			}
			double want = Math.max(0, to.demand.getOrDefault(g, 0.0) * 15 - to.stock(g));
			double unit = g.basePrice() * (pf + pt) / 2;
			double afford = unit <= 0 ? 0 : to.treasury / unit;
			double move = Math.min(Math.min(spare * 0.2, Math.max(want, 1)), Math.min(left, afford));
			if (move <= 0.01) {
				continue;
			}
			from.take(g, move);
			to.add(g, move);
			to.treasury -= move * unit;
			from.treasury += move * unit;
			worth += move * unit;
			left -= move;
		}
		return worth;
	}

	// ------------------------------------------------------------------ culture

	/** Contact pulls cultures together; isolation lets them wander. */
	static void culture(WorldState w, Map<Integer, Site> sites, Random r) {
		Map<Integer, Map<CultureValue, Float>> pull = new HashMap<>();
		for (Relation rel : w.relations) {
			Edge e = w.edge(rel.a, rel.b);
			Site x = sites.get(rel.a);
			Site y = sites.get(rel.b);
			if (e == null || !e.known || x == null || y == null || rel.status == Relation.Status.WAR) {
				continue;
			}
			// what touches a culture is people coming and going: goods actually traded, allies, and a little plain neighbourliness
			double contact = 0.15 + Math.min(1, rel.tradedThisSeason / FULL_CONTACT_TRADE) + (rel.has(Relation.Treaty.ALLIANCE) ? 0.3 : 0);
			double hardness = 1 + e.cost / 400;
			contact /= hardness * hardness; // contact falls away fast over hard ways
			for (CultureValue v : CultureValue.values()) {
				float d = y.value(v) - x.value(v);
				pull.computeIfAbsent(x.id, k -> new HashMap<>()).merge(v, (float) (d * 0.03 * contact), Float::sum);
				pull.computeIfAbsent(y.id, k -> new HashMap<>()).merge(v, (float) (-d * 0.03 * contact), Float::sum);
			}
			if (rel.has(Relation.Treaty.TRADE)) {
				x.customs.outsiders = clamp(x.customs.outsiders + 0.01f, 0, 1);
				y.customs.outsiders = clamp(y.customs.outsiders + 0.01f, 0, 1);
			}
		}
		for (Site s : sites.values()) {
			Map<CultureValue, Float> p = pull.getOrDefault(s.id, Map.of());
			for (CultureValue v : CultureValue.values()) {
				float drift = (float) r.nextGaussian() * 0.012f;
				s.customs.setValue(v, s.value(v) + p.getOrDefault(v, 0f) + drift);
			}
		}
	}

	// ------------------------------------------------------------------ helpers

	static String name(Map<Integer, Site> sites, int id) {
		Site s = sites.get(id);
		return s == null ? "a distant village" : s.name;
	}

	static void say(Map<Integer, Site> sites, int id, String today, String line) {
		Site s = sites.get(id);
		if (s != null) {
			s.chronicle.accept(today + "  " + line);
		}
	}

	/** The same line in both villages' chronicles, each naming the other ("%s"). */
	static void both(Site x, Site y, String today, String pattern) {
		x.chronicle.accept(today + "  " + String.format(pattern, y.name));
		y.chronicle.accept(today + "  " + String.format(pattern, x.name));
	}

	public static float clamp(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	/** Villages reachable from {@code start} over known, passable ways. */
	public static Set<Integer> reachable(WorldState w, int start) {
		Set<Integer> seen = new HashSet<>();
		List<Integer> todo = new ArrayList<>(List.of(start));
		while (!todo.isEmpty()) {
			int v = todo.remove(todo.size() - 1);
			if (!seen.add(v)) {
				continue;
			}
			for (Edge e : w.edgesOf(v)) {
				if (e.known && e.passable) {
					todo.add(e.other(v));
				}
			}
		}
		return seen;
	}
}
