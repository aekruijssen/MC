package akru.villagers.world;

import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Governance;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Kingdoms: a village with vassals of its own becomes the capital of a realm, by conquest or by
 * allies swearing fealty to it. Each season a realm takes in its lord's new vassals, loses those
 * that broke away, falls when none are left, and its members take up the capital's laws. Members
 * don't raid each other and stand by each other in war. Pure.
 */
public final class Kingdoms {
	/** Vassals a village needs to proclaim a realm. */
	public static final int MIN_VASSALS = 2;
	/** People a village needs to lead a union of its allies. */
	public static final int UNION_POPULATION = 12;
	/** How warm and trusting allies must be to swear fealty. */
	public static final float UNION_OPINION = 60;
	public static final float UNION_TRUST = 60;
	/** Chance each season that a village with enough willing allies unites them. */
	public static final double UNION_CHANCE = 0.15;
	/** Chance each season that a willing ally of a capital joins its realm. */
	public static final double JOIN_CHANCE = 0.08;

	private static final String[] FORMS = {"Kingdom of %s", "Realm of %s", "%s Crown", "High Lordship of %s"};
	private static final String[] COINS = {"crowns", "marks", "sovereigns", "nobles"};

	private Kingdoms() {
	}

	/** The capital and every village under it (its vassals, and theirs). */
	public static List<Integer> members(WorldState w, int capital) {
		Set<Integer> out = new LinkedHashSet<>();
		out.add(capital);
		List<Integer> todo = new ArrayList<>(List.of(capital));
		while (!todo.isEmpty()) {
			int lord = todo.remove(0);
			for (Relation r : w.relationsOf(lord)) {
				Integer v = r.vassal();
				if (r.overlord != null && r.overlord == lord && v != null && out.add(v)) {
					todo.add(v);
				}
			}
		}
		return new ArrayList<>(out);
	}

	/** The realm a village belongs to, if any. */
	@Nullable
	public static Kingdom of(WorldState w, int village) {
		for (Kingdom k : w.kingdoms) {
			if (k.has(village)) {
				return k;
			}
		}
		return null;
	}

	/** True if the two are in the same realm. */
	public static boolean together(WorldState w, int a, int b) {
		Kingdom k = of(w, a);
		return k != null && k.has(b);
	}

	/** True if this village is someone's vassal. */
	static boolean vassal(WorldState w, int v) {
		for (Relation r : w.relationsOf(v)) {
			if (r.overlord != null && r.overlord != v) {
				return true;
			}
		}
		return false;
	}

	/** The realm's name, from its capital. */
	public static String name(String capital) {
		return String.format(FORMS[Math.floorMod(capital.hashCode(), FORMS.length)], capital);
	}

	public static String coin(String capital) {
		return capital + " " + COINS[Math.floorMod(capital.hashCode() / 7, COINS.length)];
	}

	/** The share of a member's treasury the crown takes each season. */
	public static final double TAX = 0.05;
	/** A member with fewer days of food than this is sent relief, if the crown can spare it. */
	public static final double RELIEF_FOOD_DAYS = 5;
	/** The most the crown sends a member in one season. */
	public static final double RELIEF_MAX = 30;

	/** The ruler's title, by the style of the realm's name. */
	public static String title(String realm) {
		if (realm.startsWith("High Lordship")) {
			return "High Lord";
		}
		if (realm.endsWith("Crown")) {
			return "Crowned Head";
		}
		if (realm.startsWith("Realm")) {
			return "Sovereign";
		}
		return "Monarch";
	}

	/**
	 * The crown's season: the capital's leader reigns (a new leader there is a new ruler, crowned or
	 * succeeding), members pay their taxes into the crown's treasury, and the crown sends relief to
	 * members going hungry.
	 */
	static void crown(WorldState w, Kingdom k, Map<Integer, Site> sites, String today) {
		crown(w, k, sites, today, null);
	}

	/** The chance, at a succession, that a bold member's leader claims the crown for themselves. */
	public static final double PRETENDER_CHANCE = 0.3;

	/**
	 * A pretender at a succession: the boldest member village's leader claims the crown. If their
	 * village is strong enough beside the capital they carry it out of the realm; otherwise the
	 * claim fails and the new ruler is the surer for it. Returns the pretender's village, or null.
	 */
	@org.jetbrains.annotations.Nullable
	static Site pretender(WorldState w, Kingdom k, Map<Integer, Site> sites, String ruler, String today, Random r) {
		Site capital = sites.get(k.capital);
		Site claimant = null;
		for (int m : k.members) {
			Site s = sites.get(m);
			if (m == k.capital || s == null || s.leaderName == null && s.leader == null) {
				continue;
			}
			if (claimant == null || s.boldness > claimant.boldness) {
				claimant = s;
			}
		}
		if (capital == null || claimant == null || r.nextDouble() >= PRETENDER_CHANCE * (1 + claimant.boldness)) {
			return null;
		}
		String who = claimant.leaderName != null ? claimant.leaderName : claimant.leader;
		String claim = who + " of " + claimant.name + " claimed the crown of the " + k.name + " against " + ruler + ".";
		String end;
		double odds = claimant.strength() / Math.max(1, claimant.strength() + capital.strength());
		if (r.nextDouble() < odds) {
			for (Relation rel : w.relationsOf(claimant.id)) {
				if (rel.overlord != null && rel.overlord != claimant.id) {
					rel.overlord = null;
					rel.remember(today, who + " of " + claimant.name + " claimed the crown and threw off the " + k.name, -0.5f);
				}
			}
			end = "The realm split over it: " + claimant.name + " would not bend the knee to " + ruler + ", and broke from the " + k.name + ".";
		} else {
			end = "The claim came to nothing; the lords of the " + k.name + " stood by " + ruler + ".";
		}
		for (String line : List.of(claim, end)) {
			k.history.add(today + "  " + line);
			w.addChronicle(today + "  " + line);
			capital.chronicle.accept(today + "  " + line);
			claimant.chronicle.accept(today + "  " + line);
		}
		return claimant;
	}

	static void crown(WorldState w, Kingdom k, Map<Integer, Site> sites, String today, @org.jetbrains.annotations.Nullable Random r) {
		Site capital = sites.get(k.capital);
		if (capital == null) {
			return;
		}
		if (k.rulerTitle == null || k.rulerTitle.isEmpty()) {
			k.rulerTitle = title(k.name);
		}
		String leader = capital.leaderName != null ? capital.leaderName : capital.leader;
		if (leader != null && !leader.equals(k.ruler)) {
			String line;
			if (k.ruler == null || k.ruler.isEmpty()) {
				line = leader + " was crowned " + k.rulerTitle + " of the " + k.name + ".";
			} else {
				k.rulers.add(k.ruler + ", " + k.reignSince + " to " + today);
				line = leader + " succeeded " + k.ruler + " as " + k.rulerTitle + " of the " + k.name + ".";
			}
			boolean succession = k.ruler != null && !k.ruler.isEmpty();
			k.ruler = leader;
			k.reignSince = today;
			k.history.add(today + "  " + line);
			w.addChronicle(today + "  " + line);
			for (int m : k.members) {
				Site s = sites.get(m);
				if (s != null) {
					s.chronicle.accept(today + "  " + line);
				}
			}
			if (succession && r != null) {
				pretender(w, k, sites, leader, today, r);
			}
		}
		double taxes = 0;
		for (int m : k.members) {
			Site s = sites.get(m);
			if (m == k.capital || s == null || s.economy == null || s.economy.treasury <= 0) {
				continue;
			}
			double t = s.economy.treasury * k.taxRate;
			s.economy.treasury -= t;
			taxes += t;
		}
		k.treasury += taxes;
		k.lastTaxes = taxes;
		double relief = 0;
		for (int m : k.members) {
			Site s = sites.get(m);
			if (s == null || s.economy == null || s.economy.foodDays() >= RELIEF_FOOD_DAYS || k.treasury < 1) {
				continue;
			}
			double give = Math.min(RELIEF_MAX, k.treasury * 0.4);
			k.treasury -= give;
			s.economy.treasury += give;
			relief += give;
			String line = "The " + k.rulerTitle + " sent " + Math.round(give) + " emeralds from the crown to relieve " + s.name + "'s hunger.";
			k.history.add(today + "  " + line);
			s.chronicle.accept(today + "  " + line);
		}
		k.lastRelief = relief;
	}

	/** The season's turn for the realms. */
	public static void season(WorldState w, Map<Integer, Site> sites, String today, Random r) {
		// the realms that are: who's in them now, and those that fell
		for (Iterator<Kingdom> it = w.kingdoms.iterator(); it.hasNext(); ) {
			Kingdom k = it.next();
			Site capital = sites.get(k.capital);
			List<Integer> now = capital == null || vassal(w, k.capital) ? List.of() : members(w, k.capital);
			if (now.size() < 2) {
				String line = "The " + k.name + " fell apart" + (capital == null ? "." : ": no village owes " + capital.name + " fealty any more.");
				w.addChronicle(today + "  " + line);
				for (int m : k.members) {
					Site s = sites.get(m);
					if (s != null) {
						s.chronicle.accept(today + "  " + line);
					}
				}
				it.remove();
				continue;
			}
			for (int m : now) {
				if (!k.has(m) && sites.get(m) != null) {
					String line = sites.get(m).name + " came into the " + k.name + ".";
					k.history.add(today + "  " + line);
					sites.get(m).chronicle.accept(today + "  We came into the " + k.name + ", under " + capital.name + ".");
					capital.chronicle.accept(today + "  " + line);
				}
			}
			for (int m : k.members) {
				if (!now.contains(m) && sites.get(m) != null) {
					String line = sites.get(m).name + " broke away from the " + k.name + ".";
					k.history.add(today + "  " + line);
					w.addChronicle(today + "  " + line);
					capital.chronicle.accept(today + "  " + line);
				}
			}
			k.members = new ArrayList<>(now);
			crown(w, k, sites, today, r);
		}
		// new realms by conquest: a free village with vassals enough
		for (Site s : sorted(sites)) {
			if (of(w, s.id) != null || vassal(w, s.id)) {
				continue;
			}
			List<Integer> m = members(w, s.id);
			if (m.size() - 1 >= MIN_VASSALS) {
				proclaim(w, sites, s, m, "conquest", today);
			}
		}
		// new realms by union, and allies joining a realm, of their own free will
		for (Site s : sorted(sites)) {
			if (vassal(w, s.id)) {
				continue;
			}
			Kingdom mine = of(w, s.id);
			if (mine != null && mine.capital != s.id) {
				continue;
			}
			List<Site> willing = willing(w, sites, s);
			if (mine == null && willing.size() >= MIN_VASSALS && s.population >= UNION_POPULATION
					&& r.nextDouble() < UNION_CHANCE * (1 + s.boldness)) {
				for (Site a : willing) {
					swear(w, a, s, today);
				}
				proclaim(w, sites, s, members(w, s.id), "union", today);
			} else if (mine != null) {
				for (Site a : willing) {
					if (r.nextDouble() < JOIN_CHANCE) {
						swear(w, a, s, today);
						mine.members.add(a.id);
						mine.history.add(today + "  " + a.name + " swore fealty and came into the realm.");
						a.chronicle.accept(today + "  We swore fealty to " + s.name + " and came into the " + mine.name + ".");
						s.chronicle.accept(today + "  " + a.name + " swore fealty to us and came into the " + mine.name + ".");
						w.addChronicle(today + "  " + a.name + " joined the " + mine.name + ".");
					}
				}
			}
		}
		// shared law: each member takes up one of the capital's laws it hasn't got
		for (Kingdom k : w.kingdoms) {
			Site capital = sites.get(k.capital);
			if (capital == null) {
				continue;
			}
			for (int m : k.members) {
				Site s = sites.get(m);
				if (s == null || m == k.capital) {
					continue;
				}
				Governance.Law law = missing(capital.laws, s.laws);
				if (law != null) {
					Governance.Law copy = new Governance.Law();
					copy.name = law.name;
					copy.text = law.text;
					copy.enacted = today;
					copy.why = "the law of the " + k.name;
					s.laws.add(copy);
					s.chronicle.accept(today + "  The " + law.name + " of " + capital.name + " became our law too, as the law of the " + k.name + ".");
				}
			}
		}
	}

	/** The first law in force at the capital that's not in force here. */
	@Nullable
	static Governance.Law missing(List<Governance.Law> capital, List<Governance.Law> here) {
		for (Governance.Law l : capital) {
			if (l.repealed != null || l.name == null) {
				continue;
			}
			boolean has = here.stream().anyMatch(h -> h.repealed == null && l.name.equalsIgnoreCase(h.name));
			if (!has) {
				return l;
			}
		}
		return null;
	}

	/** Allies of {@code s} warm and trusting enough, and smaller, to swear fealty to it. */
	static List<Site> willing(WorldState w, Map<Integer, Site> sites, Site s) {
		List<Site> out = new ArrayList<>();
		for (Relation r : w.relationsOf(s.id)) {
			Site o = sites.get(r.other(s.id));
			if (o == null || !r.has(Relation.Treaty.ALLIANCE) || r.opinion < UNION_OPINION || r.trust < UNION_TRUST
					|| r.status != Relation.Status.PEACE || r.overlord != null || o.population >= s.population
					|| of(w, o.id) != null || vassal(w, o.id) || members(w, o.id).size() > 1) {
				continue;
			}
			// a proud, free-minded village won't bow, however friendly
			if (o.value(CultureValue.HONOUR) > 0.8 && o.boldness > 0.5) {
				continue;
			}
			out.add(o);
		}
		out.sort(Comparator.comparingInt(x -> x.id));
		return out;
	}

	static void swear(WorldState w, Site vassal, Site lord, String today) {
		Relation r = w.relation(vassal.id, lord.id);
		if (r == null) {
			return;
		}
		r.overlord = lord.id;
		r.remember(today, vassal.name + " swore fealty to " + lord.name, 0.2f);
	}

	static Kingdom proclaim(WorldState w, Map<Integer, Site> sites, Site capital, List<Integer> members, String how, String today) {
		Kingdom k = new Kingdom();
		k.id = w.kingdoms.stream().mapToInt(x -> x.id).max().orElse(0) + 1;
		k.name = name(capital.name);
		k.capital = capital.id;
		k.members = new ArrayList<>(members);
		k.founded = today;
		k.how = how;
		k.coin = coin(capital.name);
		List<String> names = new ArrayList<>();
		for (int m : members) {
			if (m != capital.id && sites.get(m) != null) {
				names.add(sites.get(m).name);
			}
		}
		String under = String.join(", ", names);
		String line = how.equals("conquest")
				? capital.name + " proclaimed the " + k.name + ", ruling " + under + " by right of conquest."
				: under + " swore fealty to " + capital.name + ", and the " + k.name + " was founded.";
		k.history.add(today + "  " + line);
		w.kingdoms.add(k);
		w.addChronicle(today + "  " + line);
		capital.chronicle.accept(today + "  " + line + (capital.leader != null ? " " + capital.leader + " is at its head." : ""));
		for (int m : members) {
			Site s = sites.get(m);
			if (s != null && m != capital.id) {
				s.chronicle.accept(today + "  We came into the " + k.name + ", under " + capital.name + ".");
			}
		}
		k.rulerTitle = title(k.name);
		String leader = capital.leaderName != null ? capital.leaderName : capital.leader;
		if (leader != null) {
			k.ruler = leader;
			k.reignSince = today;
			k.history.add(today + "  " + leader + " was crowned " + k.rulerTitle + ".");
		}
		return k;
	}

	private static List<Site> sorted(Map<Integer, Site> sites) {
		List<Site> out = new ArrayList<>(sites.values());
		out.sort(Comparator.comparingInt(s -> s.id));
		return out;
	}
}
