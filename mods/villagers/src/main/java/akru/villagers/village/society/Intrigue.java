package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A village's intrigues, each season: plots against a leader who's losing their people's trust
 * (which may succeed and put the ringleader in their place, or be found out and come to nothing),
 * family rivalries that harden into feuds, and feuds that flare. Drama, not bloodshed: no one dies
 * of it. Pure.
 */
public final class Intrigue {
	/** Below this legitimacy, someone begins to plot. */
	public static final float UNEASY = 50;
	/** A season's chance of a plot at legitimacy {@link #UNEASY}; it rises as trust falls. */
	public static final double PLOT_CHANCE = 0.08;

	private Intrigue() {
	}

	/** Someone who might plot: their boldness (-1..1) and family name. */
	public record Plotter(Ref who, float boldness, String family) {
	}

	/** What happened: the lines for the chronicle, and the event's kind. */
	public record Happening(String line, HistoricalEvent.Kind kind) {
	}

	public static double plotChance(float legitimacy) {
		if (legitimacy >= UNEASY) {
			return 0;
		}
		return Math.min(0.35, PLOT_CHANCE + (UNEASY - legitimacy) / 200.0);
	}

	public static double plotSucceeds(float legitimacy, float boldness, float factionInfluence) {
		return Math.max(0.05, Math.min(0.8, 0.2 + (UNEASY - legitimacy) / 100.0 + boldness * 0.15 + factionInfluence / 400.0));
	}

	/**
	 * The season's intrigues.
	 *
	 * @param people the village's grown people, other than the leader
	 * @param today  the date, for the record
	 */
	public static List<Happening> season(Society s, List<Plotter> people, @Nullable String leaderFamily, Random r, String today) {
		List<Happening> out = new ArrayList<>();
		Governance g = s.governance;
		if (g.leader != null && r.nextDouble() < plotChance(g.legitimacy)) {
			plot(s, people, leaderFamily, r, today, out);
		}
		for (Tie t : new ArrayList<>(s.ties)) {
			if (t.kind == Tie.Kind.RIVALRY && t.strength > 60 && r.nextDouble() < 0.1) {
				t.kind = Tie.Kind.FEUD;
				t.since = today;
				out.add(new Happening("The rivalry between the " + t.aName + " and " + t.bName + " families hardened into a feud.", HistoricalEvent.Kind.FEUD));
			} else if (t.kind == Tie.Kind.FEUD && r.nextDouble() < 0.25) {
				t.strength = Math.min(100, t.strength + 10);
				out.add(new Happening(flare(t, r), HistoricalEvent.Kind.FEUD));
			}
		}
		return out;
	}

	static String flare(Tie t, Random r) {
		String a = "the " + t.aName + "s";
		String b = "the " + t.bName + "s";
		return switch (r.nextInt(5)) {
			case 0 -> capital(a) + " and " + b + " came to blows at the well. No one was badly hurt, but no one has forgotten.";
			case 1 -> "Someone let " + b + "' animals out. " + capital(b) + " blame " + a + ".";
			case 2 -> capital(a) + " refused to sit with " + b + " at the tavern, and said why, loudly.";
			case 3 -> "A wedding guest list left out " + b + ". " + capital(a) + " say it was an oversight.";
			default -> capital(a) + " and " + b + " argued over a boundary stone until the elders were called.";
		};
	}

	private static void plot(Society s, List<Plotter> people, @Nullable String leaderFamily, Random r, String today, List<Happening> out) {
		Governance g = s.governance;
		// the ringleader: the head of a faction, if one stands against the leader; else the boldest
		Organization faction = null;
		for (Organization o : s.organizations) {
			if (o.active() && o.kind == Organization.Kind.FACTION && o.leader != null && !o.leader.is(g.leader.id)
					&& (faction == null || o.influence > faction.influence)) {
				faction = o;
			}
		}
		Plotter ring = null;
		for (Plotter p : people) {
			if (p.who().is(g.leader.id)) {
				continue;
			}
			if (faction != null && faction.leader.is(p.who().id)) {
				ring = p;
				break;
			}
			if (ring == null || p.boldness() > ring.boldness()) {
				ring = p;
			}
		}
		if (ring == null) {
			return;
		}
		Plotter leaderOfPlot = ring;
		String title = g.title();
		Ref old = g.leader;
		boolean won = r.nextDouble() < plotSucceeds(g.legitimacy, ring.boldness(), faction == null ? 0 : faction.influence);
		String by = faction != null ? ring.who().name + " and " + faction.name : ring.who().name;
		if (won) {
			Governance.Term current = g.currentTerm();
			if (current != null && current.to == null) {
				current.to = today;
				current.ended = "overthrown by " + ring.who().name;
			}
			Governance.Term t = new Governance.Term();
			t.person = new Ref(ring.who().id, ring.who().name);
			t.title = title;
			t.type = g.type;
			t.from = today;
			g.terms.add(t);
			g.leader = t.person;
			g.since = today;
			g.legitimacy = 35;
			g.council.removeIf(c -> c.is(old.id));
			if (g.council.stream().noneMatch(c -> c.is(leaderOfPlot.who().id))) {
				g.council.add(0, g.leader);
			}
			if (faction != null) {
				faction.influence = Math.min(100, faction.influence + 15);
			}
			out.add(new Happening("In a plot hatched by " + by + ", " + title + " " + old.name + " was put out of office. " + ring.who().name
					+ " took their place, to mixed feelings.", HistoricalEvent.Kind.COUP));
		} else {
			g.legitimacy = Math.min(100, g.legitimacy + 8);
			g.council.removeIf(c -> c.is(leaderOfPlot.who().id));
			if (faction != null) {
				faction.influence = Math.max(5, faction.influence / 2);
			}
			out.add(new Happening("A plot by " + by + " against " + title + " " + old.name + " was found out. " + ring.who().name
					+ " was shamed before the village, and the " + title + "'s hand is the stronger for it.", HistoricalEvent.Kind.OTHER));
			if (leaderFamily != null && !leaderFamily.isEmpty() && !leaderFamily.equals(ring.family()) && !ring.family().isEmpty()) {
				rivals(s, leaderFamily, ring.family(), "the plot of " + today, today);
			}
		}
	}

	/** Two families become rivals (or their rivalry deepens). */
	public static void rivals(Society s, String a, String b, String about, String today) {
		for (Tie t : s.ties) {
			if ((t.aName.equals(a) && t.bName.equals(b)) || (t.aName.equals(b) && t.bName.equals(a))) {
				t.strength = Math.min(100, t.strength + 20);
				return;
			}
		}
		Tie t = new Tie();
		t.a = Tie.family(a);
		t.aName = a;
		t.b = Tie.family(b);
		t.bName = b;
		t.kind = Tie.Kind.RIVALRY;
		t.about = about;
		t.since = today;
		t.strength = 55;
		s.ties.add(t);
	}

	/** A marriage between two feuding families ends their feud. Returns the line for the chronicle, or null. */
	@Nullable
	public static String wed(Society s, String a, String b, String today) {
		for (Tie t : new ArrayList<>(s.ties)) {
			if (t.kind == Tie.Kind.FEUD && ((t.aName.equals(a) && t.bName.equals(b)) || (t.aName.equals(b) && t.bName.equals(a)))) {
				s.ties.remove(t);
				return "A marriage between the " + a + " and " + b + " families ended their feud.";
			}
		}
		return null;
	}

	static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}
}
