package akru.villagers.player;

import akru.villagers.village.build.Project;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.world.Relation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Decides what a village asks players for, from its real state, and which requests no longer make
 * sense. Pure: the village and its neighbours come in as {@link Input}.
 */
public final class QuestBoard {
	public static final int MAX_OPEN = 4;
	/** Stores this short (in days of use) are worth asking for. */
	public static final double SHORT_DAYS = 7;
	/** ...and once they last this long again, the request is taken down. */
	public static final double ENOUGH_DAYS = 20;
	/** Asking for enough to last this many days. */
	public static final double ASK_DAYS = 14;
	public static final int MIN_ASK = 8;
	public static final int MAX_ASK = 64;
	public static final int SUPPLY_DAYS = 30;
	public static final int HUNT_DAYS = 20;
	public static final int LETTER_DAYS = 40;
	/** A hunt is called within this many days of an attack. */
	public static final int HUNT_AFTER_ATTACK = 20;
	public static final int HUNT_KILLS = 8;
	/** Pay is this much over what the goods are worth at the village's prices. */
	public static final double MARKUP = 1.25;
	public static final int MAX_REWARD = 20;

	/** A village this one knows the way to. */
	public record Neighbour(int id, String name, Relation.Status status, float opinion, boolean ally, boolean trades, int travelDays) {
	}

	/**
	 * @param trouble the disaster the village is suffering ("the flood"), or null
	 * @param relief  the goods that help most with it
	 */
	public record Input(String village, Economy economy, @Nullable Project project, int daysSinceAttack, List<Neighbour> neighbours, long today,
			String date, @Nullable String trouble, List<Good> relief) {
		public Input(String village, Economy economy, @Nullable Project project, int daysSinceAttack, List<Neighbour> neighbours, long today,
				String date) {
			this(village, economy, project, daysSinceAttack, neighbours, today, date, null, List.of());
		}
	}

	/** Requests after a disaster pay this much more. */
	public static final double RELIEF_MARKUP = 1.5;

	private QuestBoard() {
	}

	/** Takes down requests that are done, out of date or no longer needed; returns them. */
	public static List<Quest> close(List<Quest> open, Input in) {
		List<Quest> closed = new ArrayList<>();
		for (Iterator<Quest> it = open.iterator(); it.hasNext(); ) {
			Quest q = it.next();
			boolean gone = q.complete() || q.expired(in.today());
			if (!gone && q.kind == Quest.Kind.SUPPLY && q.good != null && in.economy() != null) {
				gone = in.economy().daysOf(q.good) >= ENOUGH_DAYS;
			}
			if (!gone && q.kind == Quest.Kind.BUILD && q.good != null) {
				Project p = in.project();
				gone = p == null || p.needs.getOrDefault(q.good, 0.0) <= 1e-9;
			}
			if (!gone && q.kind == Quest.Kind.LETTER && q.to != null) {
				gone = in.neighbours().stream().noneMatch(n -> n.id() == q.to && n.status() != Relation.Status.WAR);
			}
			if (gone) {
				it.remove();
				closed.add(q);
			}
		}
		return closed;
	}

	/** New requests for this week, given what's already posted. Ids start at {@code nextId}. */
	public static List<Quest> plan(List<Quest> open, Input in, Random r, int nextId) {
		List<Quest> out = new ArrayList<>();
		Economy e = in.economy();
		int id = nextId;
		if (e == null) {
			return out;
		}
		double budget = Math.max(0, e.treasury * 0.5 - open.stream().mapToInt(q -> q.reward - q.paid).sum());
		// materials for what's being built
		Project p = in.project();
		if (p != null && !p.supplied() && none(open, out, Quest.Kind.BUILD)) {
			for (Map.Entry<Good, Double> n : p.needs.entrySet()) {
				double short_ = n.getValue() - e.stock(n.getKey());
				if (n.getValue() > 1e-9 && short_ > 1) {
					int count = clamp((int) Math.ceil(short_));
					Quest q = goods(id++, Quest.Kind.BUILD, n.getKey(), count, e, budget, in,
							n.getKey().displayName() + " for the " + p.kind.displayName().toLowerCase(),
							"The village is building a " + p.kind.displayName().toLowerCase() + " and is short of " + n.getKey().displayName().toLowerCase() + ".");
					budget -= q.reward;
					out.add(q);
					break;
				}
			}
		}
		// relief after a disaster: the good that helps most and is shortest
		if (in.trouble() != null && open.stream().noneMatch(q -> q.relief) && open.size() + out.size() < MAX_OPEN) {
			Good worst = null;
			double fewest = ENOUGH_DAYS;
			for (Good g : in.relief()) {
				double need = e.demand.getOrDefault(g, 0.0);
				if (need <= 1e-9 || has(open, out, g)) {
					continue;
				}
				double days = e.daysOf(g);
				if (days < fewest) {
					fewest = days;
					worst = g;
				}
			}
			if (worst != null) {
				double need = e.demand.getOrDefault(worst, 0.0);
				int count = clamp((int) Math.ceil(need * ASK_DAYS - e.stock(worst)));
				Quest q = goods(id++, Quest.Kind.SUPPLY, worst, count, e, budget, in, worst.displayName() + " after " + in.trouble(),
						"After " + in.trouble() + ", the village needs " + worst.displayName().toLowerCase() + ". It pays more, and won't forget who helped.");
				q.relief = true;
				q.reward = (int) Math.max(0, Math.min(Math.min(MAX_REWARD, budget), Math.round(q.reward * RELIEF_MARKUP)));
				budget -= q.reward;
				out.add(q);
			}
		}
		// the scarcest good with a real use
		Good scarcest = null;
		double fewest = SHORT_DAYS;
		for (Good g : Good.values()) {
			double need = e.demand.getOrDefault(g, 0.0);
			if (need <= 1e-9 || has(open, out, g)) {
				continue;
			}
			double days = e.daysOf(g);
			if (days < fewest) {
				fewest = days;
				scarcest = g;
			}
		}
		if (scarcest != null && open.size() + out.size() < MAX_OPEN) {
			double need = e.demand.getOrDefault(scarcest, 0.0);
			int count = clamp((int) Math.ceil(need * ASK_DAYS - e.stock(scarcest)));
			Quest q = goods(id++, Quest.Kind.SUPPLY, scarcest, count, e, budget, in, scarcest.displayName() + " for the stores",
					"The stores have only " + Math.round(fewest) + " days' " + scarcest.displayName().toLowerCase() + " left.");
			budget -= q.reward;
			out.add(q);
		}
		// a hunt after an attack
		if (in.daysSinceAttack() <= HUNT_AFTER_ATTACK && none(open, out, Quest.Kind.HUNT) && open.size() + out.size() < MAX_OPEN) {
			Quest q = new Quest();
			q.id = id++;
			q.kind = Quest.Kind.HUNT;
			q.title = "Hunt the monsters around " + in.village();
			q.reason = "Monsters attacked the village lately. Kill them near the village.";
			q.count = HUNT_KILLS;
			q.reward = (int) Math.min(budget, HUNT_KILLS / 2.0);
			budget -= q.reward;
			stamp(q, in, HUNT_DAYS);
			out.add(q);
		}
		// a letter: peace to a neighbour it's at odds with, or news to a friend
		if (none(open, out, Quest.Kind.LETTER) && open.size() + out.size() < MAX_OPEN) {
			Neighbour peace = null;
			Neighbour friend = null;
			for (Neighbour n : in.neighbours()) {
				if (n.status() == Relation.Status.WAR) {
					continue;
				}
				boolean odds = n.status() != Relation.Status.PEACE || n.opinion() < -10;
				if (odds && (peace == null || n.opinion() < peace.opinion())) {
					peace = n;
				} else if (!odds && (n.ally() || n.trades()) && (friend == null || n.opinion() > friend.opinion())) {
					friend = n;
				}
			}
			Neighbour to = peace != null ? peace : friend != null && r.nextDouble() < 0.35 ? friend : null;
			if (to != null) {
				Quest q = new Quest();
				q.id = id++;
				q.kind = Quest.Kind.LETTER;
				q.to = to.id();
				q.toName = to.name();
				q.peace = to == peace;
				q.title = (q.peace ? "A letter of peace to " : "News for ") + to.name();
				q.reason = q.peace ? in.village() + " wants to mend things with " + to.name() + ". Take the letter from anyone here and give it to anyone there."
						: in.village() + " has news for its friends in " + to.name() + ". Take the letter from anyone here and give it to anyone there.";
				q.count = 1;
				q.reward = (int) Math.max(0, Math.min(budget, 2 + to.travelDays()));
				stamp(q, in, LETTER_DAYS);
				out.add(q);
			}
		}
		return out;
	}

	/** What a letter does when it arrives: how much the two villages' opinion of each other rises. */
	public static float letterOpinion(boolean peace) {
		return peace ? 12 : 4;
	}

	static Quest goods(int id, Quest.Kind kind, Good g, int count, Economy e, double budget, Input in, String title, String reason) {
		Quest q = new Quest();
		q.id = id;
		q.kind = kind;
		q.good = g;
		q.count = count;
		q.title = title;
		q.reason = reason;
		double worth = count * g.basePrice() * e.price(g) * MARKUP;
		q.reward = (int) Math.max(0, Math.min(Math.min(MAX_REWARD, budget), Math.max(1, Math.round(worth))));
		stamp(q, in, SUPPLY_DAYS);
		return q;
	}

	private static void stamp(Quest q, Input in, int days) {
		q.posted = in.date();
		q.postedDay = in.today();
		q.expires = in.today() + days;
	}

	static int clamp(int n) {
		return Math.max(MIN_ASK, Math.min(MAX_ASK, n));
	}

	private static boolean none(List<Quest> a, List<Quest> b, Quest.Kind k) {
		return a.stream().noneMatch(q -> q.kind == k) && b.stream().noneMatch(q -> q.kind == k);
	}

	private static boolean has(List<Quest> a, List<Quest> b, Good g) {
		return a.stream().anyMatch(q -> q.good == g) || b.stream().anyMatch(q -> q.good == g);
	}

	/** The open request a held item could go towards: materials first, then supplies. */
	@Nullable
	public static Quest forGood(List<Quest> open, @Nullable Good g) {
		if (g == null) {
			return null;
		}
		for (Quest.Kind k : new Quest.Kind[]{Quest.Kind.BUILD, Quest.Kind.SUPPLY}) {
			for (Quest q : open) {
				if (q.kind == k && q.good == g && !q.complete()) {
					return q;
				}
			}
		}
		return null;
	}
}
