package akru.villagers.world;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;

import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * How quarrels between villages turn into fighting, and how fighting ends. Bitter, bold, warlike
 * villages that think they can win start raiding; raiding that goes on turns into war; wars end in
 * victory (tribute, vassalage, or at worst a sacking), defeat or exhaustion, followed by a truce.
 * Fighting is resolved abstractly here; the game may also show it. Pure.
 */
public final class Conflict {
	/** How far fighting may go (config {@code conflict}). */
	public enum Intensity {
		/** Quarrels, insults and embargoes, never fighting. */
		PEACEFUL,
		/** Raids, but no wars. */
		SKIRMISHES,
		/** Raids and wars; the beaten may become vassals. */
		CONQUEST,
		/** As conquest, and raids kill: the beaten may be sacked. */
		TOTAL;

		public static Intensity parse(String s) {
			try {
				return s == null ? CONQUEST : valueOf(s.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				return CONQUEST;
			}
		}

		public boolean atLeast(Intensity other) {
			return ordinal() >= other.ordinal();
		}
	}

	/**
	 * One raid or battle.
	 *
	 * @param won            the attackers won
	 * @param plunder        emeralds' worth carried off
	 * @param attackerLosses people the attackers lost (killed at TOTAL, otherwise wounded)
	 * @param defenderLosses people the defenders lost
	 * @param battle         a battle in a war rather than a raid
	 * @param sack           the village was sacked
	 */
	public record Raid(boolean won, double plunder, int attackerLosses, int defenderLosses, boolean battle, boolean sack) {
	}

	/** Two years without fighting after a war. */
	public static final int WAR_TRUCE_DAYS = 240;
	/** A season without fighting after raiding dies down. */
	public static final int RAID_TRUCE_DAYS = 60;
	/** Score at which a war is won. */
	public static final float VICTORY = 60;
	/** Score at which the winner may sack the loser (TOTAL only). */
	public static final float CRUSHING = 90;
	public static final float MAX_EXHAUSTION = 100;
	/** Wars longer than this (in weeks) end in a peace nobody won. */
	public static final int MAX_WAR_WEEKS = 104;
	/** Share of the allies' strength that joins a battle. */
	public static final double ALLY_SHARE = 0.4;
	/** Defenders fight from behind their walls and know the ground. */
	public static final double DEFENCE = 1.25;

	private Conflict() {
	}

	/**
	 * The week's fighting (or the start of it) between two villages that know each other. Returns true
	 * if they were fighting this week, so ordinary diplomacy is skipped.
	 */
	static boolean week(WorldState w, Map<Integer, Site> sites, Relation rel, Edge e, Site x, Site y, String today, long day, Random r,
			Intensity in, WorldEvents ev) {
		if (in == Intensity.PEACEFUL) {
			if (rel.fighting()) {
				peace(w, rel, x, y, today, day, "The fighting between %s and %s stopped.", "the fighting stopped", RAID_TRUCE_DAYS, ev);
			}
			return false;
		}
		if (rel.status == Relation.Status.WAR) {
			if (!in.atLeast(Intensity.CONQUEST)) {
				peace(w, rel, x, y, today, day, "The war between %s and %s ended.", "the war ended", RAID_TRUCE_DAYS, ev);
				return true;
			}
			war(w, sites, rel, today, day, r, in, ev);
			return true;
		}
		if (rel.status == Relation.Status.SKIRMISHES) {
			skirmish(w, sites, rel, e, today, day, r, in, ev);
			return true;
		}
		if (day < rel.truceUntil || !e.passable) {
			return false;
		}
		// a vassal strong enough to throw off its overlord
		Integer vassalId = rel.vassal();
		if (vassalId != null && in.atLeast(Intensity.CONQUEST)) {
			Site vassal = sites.get(vassalId);
			Site lord = sites.get(rel.overlord);
			if (vassal != null && lord != null && rel.opinion < -20 && vassal.strength() > lord.strength() * 1.1
					&& r.nextDouble() < 0.1 * (1 + vassal.boldness)) {
				declare(w, sites, rel, vassal, lord, "rebellion", today, day, ev);
				return true;
			}
		}
		if (Kingdoms.together(w, x.id, y.id)) {
			return false; // the realm keeps the peace among its own
		}
		// the angrier, bolder, more warlike of the two may start raiding
		Site a = aggression(x) >= aggression(y) ? x : y;
		Site d = a == x ? y : x;
		if ((rel.status == Relation.Status.TENSION || rel.status == Relation.Status.EMBARGO) && rel.opinion < -45) {
			double ratio = a.strength() / Math.max(1, d.strength());
			if (ratio < 0.7) {
				return false;
			}
			double chance = 0.06 * (1 + a.boldness) * (0.5 + a.value(CultureValue.MARTIAL)) * Math.min(ratio, 2) / (1 + e.cost / 1500);
			boolean pact = rel.has(Relation.Treaty.NON_AGGRESSION);
			if (pact) {
				chance *= 0.3 * (1 - a.value(CultureValue.HONOUR));
			}
			if (r.nextDouble() < chance) {
				if (pact) {
					rel.treaties.remove(Relation.Treaty.NON_AGGRESSION);
					rel.remember(today, a.name + " broke its oath of peace", -0.5f);
					w.addChronicle(today + "  " + a.name + " broke its pact of peace with " + d.name + ".");
				}
				rel.status = Relation.Status.SKIRMISHES;
				rel.treaties.remove(Relation.Treaty.TRADE);
				rel.treaties.remove(Relation.Treaty.ALLIANCE);
				rel.remember(today, "Raiders from " + a.name + " came to " + d.name, -0.4f);
				a.chronicle.accept(today + "  We began raiding " + d.name + ".");
				d.chronicle.accept(today + "  Raiders from " + a.name + " began harrying us.");
				w.addChronicle(today + "  " + a.name + " began raiding " + d.name + ".");
				return true;
			}
		}
		return false;
	}

	/** How ready a village is to pick a fight. */
	static double aggression(Site s) {
		return s.boldness + s.value(CultureValue.MARTIAL) * 2 + s.temper * 0.5 - s.warmth * 0.5;
	}

	static void skirmish(WorldState w, Map<Integer, Site> sites, Relation rel, Edge e, String today, long day, Random r, Intensity in, WorldEvents ev) {
		Site x = sites.get(rel.a);
		Site y = sites.get(rel.b);
		if (r.nextDouble() < 0.35) {
			Site a = r.nextDouble() < 0.6 ? (aggression(x) >= aggression(y) ? x : y) : (r.nextBoolean() ? x : y);
			Site d = a == x ? y : x;
			Raid raid = fight(w, sites, a, d, false, r, in);
			rel.raids++;
			report(w, rel, a, d, raid, today, in);
			ev.raid(a, d, raid, today);
		}
		Site bolder = x.boldness >= y.boldness ? x : y;
		if (in.atLeast(Intensity.CONQUEST) && rel.opinion < -65 && r.nextDouble() < 0.05 * (1 + bolder.boldness)) {
			declare(w, sites, rel, bolder, bolder == x ? y : x, "years of raiding", today, day, ev);
			return;
		}
		if (rel.opinion > -30 || r.nextDouble() < 0.015) {
			rel.status = Relation.Status.TENSION;
			rel.truceUntil = day + RAID_TRUCE_DAYS;
			WorldSim.both(x, y, today, "The raiding between us and %s died down.");
			w.addChronicle(today + "  The raiding between " + x.name + " and " + y.name + " died down.");
		}
	}

	static void declare(WorldState w, Map<Integer, Site> sites, Relation rel, Site attacker, Site defender, String cause, String today, long day,
			WorldEvents ev) {
		rel.status = Relation.Status.WAR;
		rel.treaties.clear();
		Relation.War war = new Relation.War();
		war.attacker = attacker.id;
		war.cause = cause;
		war.started = today;
		war.startDay = day;
		rel.war = war;
		rel.remember(today, attacker.name + " made war on " + defender.name + " (" + cause + ")", -0.6f);
		attacker.chronicle.accept(today + "  We went to war with " + defender.name + " (" + cause + ").");
		defender.chronicle.accept(today + "  " + attacker.name + " made war on us (" + cause + ").");
		w.addChronicle(today + "  " + attacker.name + " made war on " + defender.name + " (" + cause + ").");
		// friends of the attacked think the worse of the attacker
		for (int ally : allies(w, defender.id)) {
			if (ally == attacker.id) {
				continue;
			}
			Relation toAttacker = w.relation(ally, attacker.id);
			if (toAttacker != null) {
				toAttacker.opinion = WorldSim.clamp(toAttacker.opinion - 15, -100, 100);
				toAttacker.remember(today, attacker.name + " made war on our ally " + defender.name, -0.3f);
			}
			Site s = sites.get(ally);
			if (s != null) {
				s.chronicle.accept(today + "  Our ally " + defender.name + " was attacked by " + attacker.name + "; we stand with them.");
			}
		}
		ev.war(attacker, defender, cause, today);
	}

	static void war(WorldState w, Map<Integer, Site> sites, Relation rel, String today, long day, Random r, Intensity in, WorldEvents ev) {
		Relation.War war = rel.war;
		if (war == null) {
			rel.status = Relation.Status.TENSION;
			return;
		}
		Site a = sites.get(war.attacker);
		Site d = sites.get(rel.other(war.attacker));
		if (a == null || d == null) {
			return;
		}
		if (r.nextDouble() < 0.5) {
			Raid battle = fight(w, sites, a, d, true, r, in);
			war.battles++;
			float swing = (float) (12 + 12 * r.nextDouble());
			war.score = WorldSim.clamp(war.score + (battle.won() ? swing : -swing), -100, 100);
			// each loss weighs more on a small village
			war.attackerExhaustion += 1.5f + battle.attackerLosses() * 100f / Math.max(8, a.population);
			war.defenderExhaustion += 1.5f + battle.defenderLosses() * 100f / Math.max(8, d.population) + (battle.won() ? 3 : 0);
			report(w, rel, a, d, battle, today, in);
			ev.raid(a, d, battle, today);
		}
		war.attackerExhaustion += 0.5f;
		war.defenderExhaustion += 0.5f;
		boolean rebellion = "rebellion".equals(war.cause);
		long weeks = (day - war.startDay) / WorldSim.WEEK;
		if (war.score >= VICTORY) {
			String terms;
			if (rebellion) {
				rel.overlord = null;
				terms = a.name + " won its freedom from " + d.name;
			} else if (in == Intensity.TOTAL && war.score >= CRUSHING) {
				sack(a, d);
				rel.overlord = a.id;
				terms = a.name + " sacked " + d.name + " and made it a vassal";
			} else if (in.atLeast(Intensity.CONQUEST) && a.value(CultureValue.MARTIAL) + a.boldness * 0.5 > 0.6) {
				rel.overlord = a.id;
				terms = d.name + " became a vassal of " + a.name;
			} else {
				pay(d, a, 0.3);
				terms = d.name + " paid tribute to " + a.name;
			}
			rel.remember(today, terms, -0.5f);
			peace(w, rel, a, d, today, day, "%s won the war against %s: " + terms + ".", terms, WAR_TRUCE_DAYS, ev);
		} else if (war.score <= -VICTORY) {
			String terms;
			if (rebellion) {
				terms = d.name + " put down the rebellion of " + a.name;
				pay(a, d, 0.2);
			} else {
				pay(a, d, 0.2);
				terms = a.name + " paid reparations to " + d.name;
			}
			rel.remember(today, terms, -0.3f);
			peace(w, rel, d, a, today, day, "%s held off %s: " + terms + ".", terms, WAR_TRUCE_DAYS, ev);
		} else if (war.attackerExhaustion >= MAX_EXHAUSTION || war.defenderExhaustion >= MAX_EXHAUSTION || weeks > MAX_WAR_WEEKS) {
			rel.remember(today, "A long war that nobody won", -0.2f);
			peace(w, rel, a, d, today, day, "%s and %s made peace, worn out by war.", "neither side won", WAR_TRUCE_DAYS, ev);
		}
	}

	static void peace(WorldState w, Relation rel, Site first, Site second, String today, long day, String pattern, String terms, int truce,
			WorldEvents ev) {
		rel.status = Relation.Status.TENSION;
		rel.war = null;
		rel.truceUntil = day + truce;
		rel.treaties.remove(Relation.Treaty.ALLIANCE);
		if (truce >= WAR_TRUCE_DAYS) {
			rel.treaties.add(Relation.Treaty.NON_AGGRESSION);
		}
		String line = String.format(pattern, first.name, second.name);
		first.chronicle.accept(today + "  " + line);
		second.chronicle.accept(today + "  " + line);
		w.addChronicle(today + "  " + line);
		ev.peace(first, second, terms, today);
	}

	/** Strength of a village with its allies' help. */
	static double side(WorldState w, Map<Integer, Site> sites, Site s, Site enemy) {
		double total = s.strength();
		for (int ally : allies(w, s.id)) {
			Site a = sites.get(ally);
			if (a != null && ally != enemy.id) {
				total += a.strength() * ALLY_SHARE;
			}
		}
		return total;
	}

	static java.util.List<Integer> allies(WorldState w, int id) {
		java.util.List<Integer> out = new java.util.ArrayList<>();
		for (Relation r : w.relationsOf(id)) {
			if (r.has(Relation.Treaty.ALLIANCE)) {
				out.add(r.other(id));
			}
		}
		Kingdom k = Kingdoms.of(w, id);
		if (k != null) {
			for (int m : k.members) {
				if (m != id && !out.contains(m)) {
					out.add(m); // the realm stands together
				}
			}
		}
		return out;
	}

	/** Resolves one raid or battle and moves the plunder. */
	public static Raid fight(WorldState w, Map<Integer, Site> sites, Site a, Site d, boolean battle, Random r, Intensity in) {
		double att = (battle ? side(w, sites, a, d) : a.strength()) * (0.6 + 0.8 * r.nextDouble());
		double def = (battle ? side(w, sites, d, a) : d.strength()) * DEFENCE * (0.6 + 0.8 * r.nextDouble());
		boolean won = att > def;
		double margin = Math.abs(att - def) / Math.max(1e-9, Math.max(att, def));
		int heavy = margin > 0.4 ? 1 : 0;
		int aLoss = won ? (r.nextDouble() < 0.3 ? 1 : 0) : 1 + heavy;
		int dLoss = won ? 1 + heavy : (r.nextDouble() < 0.3 ? 1 : 0);
		aLoss = Math.min(aLoss, Math.max(0, a.population / 4));
		dLoss = Math.min(dLoss, Math.max(0, d.population / 4));
		double plunder = won ? plunder(a, d, 0.05 + 0.15 * margin) : 0;
		if (in == Intensity.TOTAL) {
			a.population -= aLoss;
			d.population -= dLoss;
			a.militia = Math.max(0, a.militia - aLoss);
			d.militia = Math.max(0, d.militia - Math.min(dLoss, d.militia));
		}
		return new Raid(won, plunder, aLoss, dLoss, battle, false);
	}

	/** Raiders carry off a share of the defenders' food, goods and emeralds (as much as they can carry). */
	static double plunder(Site a, Site d, double share) {
		Economy from = d.economy;
		Economy to = a.economy;
		if (from == null || to == null) {
			return 0;
		}
		double carry = Math.max(5, a.population * 3.0);
		double worth = 0;
		for (Good g : Good.values()) {
			if (carry <= 0) {
				break;
			}
			if (!g.food() && g != Good.TOOLS && g != Good.ARMS && g != Good.WOOL && g != Good.LEATHER) {
				continue;
			}
			double take = Math.min(from.stock(g) * share, carry);
			if (take > 0.01) {
				from.take(g, take);
				to.add(g, take);
				carry -= take;
				worth += take * g.basePrice();
			}
		}
		double coins = Math.max(0, from.treasury) * share * 0.7;
		from.treasury -= coins;
		to.treasury += coins;
		return worth + coins;
	}

	/** The winner strips the loser: half of everything worth carrying. */
	static void sack(Site winner, Site loser) {
		plunder(winner, loser, 0.5);
		loser.population = Math.max(0, loser.population - Math.max(1, loser.population / 5));
	}

	/** Tribute or reparations: a share of the treasury. */
	static void pay(Site from, Site to, double share) {
		if (from.economy == null || to.economy == null) {
			return;
		}
		double coins = Math.max(0, from.economy.treasury) * share;
		from.economy.treasury -= coins;
		to.economy.treasury += coins;
	}

	static void report(WorldState w, Relation rel, Site a, Site d, Raid raid, String today, Intensity in) {
		String hurt = in == Intensity.TOTAL ? "killed" : "wounded";
		String what = raid.battle() ? "battle" : "raid";
		String losses = (raid.defenderLosses() > 0 ? raid.defenderLosses() + " of " + d.name + " " + hurt : "")
				+ (raid.attackerLosses() > 0 ? (raid.defenderLosses() > 0 ? ", " : "") + raid.attackerLosses() + " of " + a.name + " " + hurt : "");
		String loot = raid.plunder() >= 1 ? "; they carried off " + Math.round(raid.plunder()) + " emeralds' worth" : "";
		if (raid.won()) {
			a.chronicle.accept(today + "  Our " + what + " on " + d.name + " succeeded" + loot + (losses.isEmpty() ? "" : " (" + losses + ")") + ".");
			d.chronicle.accept(today + "  " + a.name + " " + (raid.battle() ? "beat us in battle" : "raided us") + loot.replace("they carried", "and carried")
					+ (losses.isEmpty() ? "" : " (" + losses + ")") + ".");
			rel.remember(today, a.name + (raid.battle() ? " won a battle against " : " raided ") + d.name, -0.15f);
		} else {
			a.chronicle.accept(today + "  Our " + what + " on " + d.name + " was beaten off" + (losses.isEmpty() ? "" : " (" + losses + ")") + ".");
			d.chronicle.accept(today + "  We beat off " + (raid.battle() ? "an attack" : "raiders") + " from " + a.name + (losses.isEmpty() ? "" : " (" + losses + ")") + ".");
			rel.remember(today, d.name + " beat off " + a.name, -0.1f);
		}
		rel.opinion = WorldSim.clamp(rel.opinion - 3, -100, 100);
		if (raid.battle()) {
			w.addChronicle(today + "  Battle between " + a.name + " and " + d.name + ": " + (raid.won() ? a.name : d.name) + " won.");
		}
	}
}
