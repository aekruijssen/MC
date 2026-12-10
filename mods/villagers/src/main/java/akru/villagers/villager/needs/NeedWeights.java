package akru.villagers.villager.needs;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;

import java.util.Set;

/** How much each need matters to this villager (by life stage, traits and personality). */
public final class NeedWeights {
	private NeedWeights() {
	}

	public static float[] of(LifeStage stage, Set<Trait> traits, Personality p) {
		float[] w = new float[Need.values().length];
		java.util.Arrays.fill(w, 1f);
		if (stage == LifeStage.BABY || stage == LifeStage.CHILD) {
			w[Need.RESPECT.ordinal()] = 0f;
			w[Need.FULFILMENT.ordinal()] = 0f;
			w[Need.BELONGING.ordinal()] = 1.3f;
		}
		mul(w, Need.HUNGER, 1.3f); // physical needs weigh more for everyone
		mul(w, Need.REST, 1.1f);

		if (traits.contains(Trait.AMBITIOUS)) {
			mul(w, Need.RESPECT, 1.5f);
			mul(w, Need.FULFILMENT, 1.3f);
		}
		if (traits.contains(Trait.HOMEBODY)) {
			mul(w, Need.COMFORT, 1.5f);
			mul(w, Need.BELONGING, 1.2f);
		}
		if (traits.contains(Trait.WANDERER)) {
			mul(w, Need.COMFORT, 0.7f);
		}
		if (traits.contains(Trait.COWARD)) {
			mul(w, Need.SECURITY, 1.5f);
		}
		if (traits.contains(Trait.BRAVE)) {
			mul(w, Need.SECURITY, 0.6f);
		}
		if (traits.contains(Trait.GREEDY)) {
			mul(w, Need.COMFORT, 1.3f);
		}
		if (traits.contains(Trait.ROMANTIC)) {
			mul(w, Need.BELONGING, 1.4f);
		}
		mul(w, Need.FULFILMENT, 1f + 0.3f * p.get(Axis.DILIGENCE));
		mul(w, Need.BELONGING, 1f + 0.3f * p.get(Axis.WARMTH));
		return w;
	}

	private static void mul(float[] w, Need n, float f) {
		w[n.ordinal()] *= f;
	}
}
