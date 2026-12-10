package akru.villagers.villager.ai;

import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Utility-based decisions: every intent gets a score with the reasons behind it; the best wins.
 * The scores and reasons are shown on the villager's Decisions tab so players can see why.
 */
public final class DecisionMaker {
	/** A new intent must beat the current one by this much to switch (prevents flip-flopping). */
	public static final double SWITCH_MARGIN = 0.08;

	private DecisionMaker() {
	}

	public record Option(Intent intent, double score, List<String> reasons) {
	}

	public static List<Option> evaluate(DecisionContext c) {
		List<Option> out = new ArrayList<>();
		out.add(routine(c));
		out.add(eat(c));
		out.add(rest(c));
		out.add(shelter(c));
		out.add(safety(c));
		out.add(socialize(c));
		out.add(wander(c));
		out.add(stayHome(c));
		out.add(pursueGoal(c));
		out.sort(Comparator.comparingDouble(Option::score).reversed());
		return out;
	}

	/** Pick the best option, but keep the current intent unless something is clearly better. */
	public static Option choose(List<Option> sorted, Intent current) {
		Option best = sorted.get(0);
		if (current == null || best.intent() == current) {
			return best;
		}
		for (Option o : sorted) {
			if (o.intent() == current && o.score() + SWITCH_MARGIN >= best.score()) {
				return o;
			}
		}
		return best;
	}

	private static double need(DecisionContext c, Need n) {
		return 1.0 - c.needs().get(n) / 100.0;
	}

	private static double weight(DecisionContext c, Need n) {
		return c.needWeights()[n.ordinal()];
	}

	private static Option routine(DecisionContext c) {
		List<String> r = new ArrayList<>();
		double s = 0.35;
		r.add("Daily routine");
		if (c.employed() && !c.night()) {
			double d = 0.12 * c.personality().get(Axis.DILIGENCE);
			s += d;
			if (d > 0.04) {
				r.add("Diligent");
			} else if (d < -0.04) {
				r.add("Idle by nature");
			}
		}
		if (c.playful()) {
			s -= 0.1;
			r.add("Still young: plays more than works");
		}
		if (c.retired()) {
			s -= 0.15;
			r.add("Retired");
		}
		return new Option(Intent.FOLLOW_ROUTINE, s, r);
	}

	private static Option eat(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (!c.hasFood()) {
			r.add("Has no food");
			return new Option(Intent.EAT, 0, r);
		}
		double hunger = need(c, Need.HUNGER);
		double s = Math.pow(hunger, 1.5) * weight(c, Need.HUNGER);
		if (c.needs().get(Need.HUNGER) > 65) {
			s *= 0.2;
		}
		r.add("Hunger " + Math.round(c.needs().get(Need.HUNGER)));
		return new Option(Intent.EAT, s, r);
	}

	private static Option rest(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (!c.hasHome()) {
			r.add("Has no bed");
			return new Option(Intent.REST, 0, r);
		}
		double s = need(c, Need.REST) * weight(c, Need.REST) * 0.8;
		r.add("Rest " + Math.round(c.needs().get(Need.REST)));
		if (c.night()) {
			s += 0.15;
			r.add("Night");
			if (c.traits().contains(Trait.NIGHT_OWL)) {
				s -= 0.25;
				r.add("Night owl");
			}
		}
		if (c.atHome()) {
			s *= 0.4;
		}
		return new Option(Intent.REST, Math.max(0, s), r);
	}

	private static Option shelter(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (c.sheltered() || (!c.raining() && !c.cold())) {
			r.add(c.sheltered() ? "Already sheltered" : "Fine weather");
			return new Option(Intent.SEEK_SHELTER, 0, r);
		}
		double s = need(c, Need.WARMTH) * weight(c, Need.WARMTH) * 1.1;
		if (c.raining()) {
			r.add("Raining");
		}
		if (c.cold()) {
			r.add("Cold");
		}
		r.add("Warmth " + Math.round(c.needs().get(Need.WARMTH)));
		return new Option(Intent.SEEK_SHELTER, s, r);
	}

	private static Option safety(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (c.hostilesNearby() == 0) {
			r.add("No danger nearby");
			return new Option(Intent.SEEK_SAFETY, 0, r);
		}
		double fear = need(c, Need.SECURITY) * weight(c, Need.SECURITY) * 1.3;
		fear *= 1.0 - 0.3 * c.personality().get(Axis.BOLDNESS);
		r.add(c.hostilesNearby() + " monster" + (c.hostilesNearby() == 1 ? "" : "s") + " nearby");
		if (c.traits().contains(Trait.COWARD)) {
			fear *= 1.3;
			r.add("Coward");
		}
		if (c.traits().contains(Trait.BRAVE)) {
			fear *= 0.5;
			r.add("Brave");
		}
		return new Option(Intent.SEEK_SAFETY, Math.max(0, fear), r);
	}

	private static Option socialize(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (!c.companyAvailable()) {
			r.add("No one to visit");
			return new Option(Intent.SOCIALIZE, 0, r);
		}
		double s = need(c, Need.BELONGING) * weight(c, Need.BELONGING) * 0.9 + 0.1 * c.personality().get(Axis.WARMTH);
		r.add("Belonging " + Math.round(c.needs().get(Need.BELONGING)));
		if (c.traits().contains(Trait.GOSSIP)) {
			s += 0.12;
			r.add("Gossip");
		}
		if (c.playful()) {
			s += 0.1;
			r.add("Wants to play");
		}
		if (c.night()) {
			s *= 0.3;
		}
		return new Option(Intent.SOCIALIZE, Math.max(0, s), r);
	}

	private static Option wander(DecisionContext c) {
		List<String> r = new ArrayList<>();
		double s = 0.1 + 0.2 * c.personality().get(Axis.CURIOSITY);
		float curiosity = c.personality().get(Axis.CURIOSITY);
		r.add(curiosity > 0.3 ? "Curious" : curiosity < -0.3 ? "Traditional" : "Occasional restlessness");
		if (c.traits().contains(Trait.WANDERER)) {
			s += 0.25;
			r.add("Wanderer");
		}
		if (c.traits().contains(Trait.HOMEBODY)) {
			s -= 0.2;
			r.add("Homebody");
		}
		if (c.playful()) {
			s += 0.15;
			r.add("Young and playful");
		}
		if (c.night() || c.raining() || c.hostilesNearby() > 0) {
			s *= 0.2;
			r.add(c.night() ? "Night" : c.raining() ? "Raining" : "Danger");
		}
		return new Option(Intent.WANDER, Math.max(0, s), r);
	}

	private static Option stayHome(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (!c.hasHome()) {
			r.add("Has no home");
			return new Option(Intent.STAY_HOME, 0, r);
		}
		double s = 0.05 - 0.1 * c.personality().get(Axis.BOLDNESS);
		if (c.traits().contains(Trait.HOMEBODY)) {
			s += 0.3;
			r.add("Homebody");
		}
		if (c.night()) {
			s += 0.1;
			r.add("Night");
		}
		if (c.raining()) {
			s += 0.1;
			r.add("Raining");
		}
		if (c.personality().get(Axis.BOLDNESS) < -0.3) {
			r.add("Cautious");
		}
		if (c.retired()) {
			s += 0.25;
			r.add("Retired: enjoys home");
		}
		if (r.isEmpty()) {
			r.add("Nothing keeping them home");
		}
		return new Option(Intent.STAY_HOME, Math.max(0, s), r);
	}

	private static Option pursueGoal(DecisionContext c) {
		List<String> r = new ArrayList<>();
		if (c.focusGoal() == null) {
			r.add(c.goals().isEmpty() ? "No life goals" : "Nothing to work on");
			return new Option(Intent.PURSUE_GOAL, 0, r);
		}
		r.add(c.focusAction() + " (" + c.focusGoal().displayName().toLowerCase() + ", " + Math.round(c.focusProgress() * 100) + "% there)");
		double s = 0.2 + 0.25 * (1.0 - c.focusProgress());
		double fulfilment = need(c, Need.FULFILMENT) * weight(c, Need.FULFILMENT) * 0.3;
		s += fulfilment;
		if (fulfilment > 0.1) {
			r.add("Wants purpose");
		}
		double diligence = 0.1 * c.personality().get(Axis.DILIGENCE);
		s += diligence;
		if (diligence > 0.04) {
			r.add("Driven");
		}
		if (c.traits().contains(Trait.AMBITIOUS)) {
			s += 0.1;
			r.add("Ambitious");
		}
		if (c.focusGoal() == LifeGoal.START_FAMILY && c.traits().contains(Trait.ROMANTIC)) {
			s += 0.1;
			r.add("Romantic");
		}
		if (c.focusGoal() == LifeGoal.EXPLORE && c.traits().contains(Trait.WANDERER)) {
			s += 0.1;
			r.add("Wanderer");
		}
		if (c.focusGoal() == LifeGoal.SEEK_JUSTICE && c.traits().contains(Trait.GRUDGE_HOLDER)) {
			s += 0.15;
			r.add("Holds grudges");
		}
		if (!c.focusPossible()) {
			s *= 0.25;
			r.add("Nothing to do about it right now");
		}
		if (c.night() && c.focusGoal() != LifeGoal.SEEK_JUSTICE) {
			s *= 0.3;
			r.add("Night");
		}
		if (c.retired()) {
			s *= 0.5;
			r.add("Retired");
		}
		return new Option(Intent.PURSUE_GOAL, Math.max(0, s), r);
	}
}
