package akru.villagers.villager.needs;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Trait;

import java.util.Set;

/**
 * Updates needs for elapsed time. Rates are per in-game hour (1000 ticks).
 * <ul>
 *   <li>Hunger only goes down here; eating raises it (see {@link #FOOD_VALUE_PER_HUNGER_POINT}).</li>
 *   <li>Rest drops while awake and recovers while sleeping.</li>
 *   <li>The other needs move toward a target set by the villager's situation.</li>
 * </ul>
 */
public final class NeedsUpdate {
	public static final float HUNGER_PER_HOUR = 3.5f;
	public static final float REST_LOSS_PER_HOUR = 3f;
	public static final float REST_GAIN_PER_HOUR = 12f;
	/** How fast situation-driven needs move toward their target, per hour. */
	public static final float APPROACH_PER_HOUR = 6f;
	/** Need points gained per point of vanilla food value (bread = 5 food = 25 hunger). */
	public static final float FOOD_VALUE_PER_HUNGER_POINT = 5f;

	private NeedsUpdate() {
	}

	public static void apply(Needs needs, NeedInputs in, Set<Trait> traits, double hours) {
		float h = (float) hours;
		boolean young = in.stage() == LifeStage.BABY || in.stage() == LifeStage.CHILD;

		needs.add(Need.HUNGER, -HUNGER_PER_HOUR * h * (young ? 0.8f : 1f));

		if (in.sleeping()) {
			needs.add(Need.REST, REST_GAIN_PER_HOUR * h);
		} else {
			float loss = REST_LOSS_PER_HOUR * (traits.contains(Trait.NIGHT_OWL) ? 0.7f : 1f);
			needs.add(Need.REST, -loss * h);
		}

		float step = APPROACH_PER_HOUR * h;
		needs.approach(Need.WARMTH, warmthTarget(in), step * 1.5f);
		needs.approach(Need.SECURITY, securityTarget(in, traits), step * 2f);
		needs.approach(Need.BELONGING, belongingTarget(in, traits), step);
		needs.approach(Need.RESPECT, young ? 70f : respectTarget(in), step * 0.5f);
		needs.approach(Need.FULFILMENT, young ? 70f : fulfilmentTarget(in), step * 0.5f);
		needs.approach(Need.COMFORT, comfortTarget(in), step * 0.5f);
	}

	static float warmthTarget(NeedInputs in) {
		if (in.sheltered()) {
			return 90f - 20f * in.coldness() * (in.hasHome() ? 0.5f : 1f);
		}
		return 70f - 50f * in.coldness() - (in.raining() ? 25f : 0f);
	}

	static float securityTarget(NeedInputs in, Set<Trait> traits) {
		float danger = Math.min(4, in.hostilesNearby()) * 15f + (in.hurtRecently() ? 30f : 0f);
		if (traits.contains(Trait.BRAVE)) {
			danger *= 0.5f;
		}
		if (traits.contains(Trait.COWARD)) {
			danger *= 1.5f;
		}
		float target = 80f - danger + (in.golemNearby() ? 10f : 0f) + (in.night() && in.atHome() ? 10f : 0f);
		if (in.night() && !in.atHome()) {
			target -= 10f;
		}
		return target;
	}

	static float belongingTarget(NeedInputs in, Set<Trait> traits) {
		float social = Math.min(3, in.friendsNearby()) * 15f * (traits.contains(Trait.GOSSIP) ? 1.3f : 1f);
		float family = Math.min(3, in.familyInVillage()) * 10f;
		return 25f + social + family;
	}

	static float respectTarget(NeedInputs in) {
		if (!in.employed()) {
			return 30f + 30f * in.playerStanding();
		}
		return 45f + in.rankLevel() * 15f + in.vanillaLevel() * 3f + 20f * in.playerStanding();
	}

	static float fulfilmentTarget(NeedInputs in) {
		float work = in.employed() ? (in.atWork() ? 60f : 50f) : 25f;
		return work + 35f * in.goalProgress();
	}

	static float comfortTarget(NeedInputs in) {
		return (in.hasHome() ? 20f : 0f) + in.homeQuality() * 0.5f + in.dietVariety() * 30f;
	}
}
