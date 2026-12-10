package akru.villagers.villager.goals;

import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import net.minecraft.nbt.NbtCompound;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** A villager's life goals (chosen when they become a Teenager) and which they've achieved. */
public final class Goals {
	private final List<LifeGoal> active = new ArrayList<>();
	private final EnumSet<LifeGoal> achieved = EnumSet.noneOf(LifeGoal.class);

	public List<LifeGoal> active() {
		return active;
	}

	public Set<LifeGoal> achieved() {
		return achieved;
	}

	public boolean isEmpty() {
		return active.isEmpty() && achieved.isEmpty();
	}

	/** Mark a goal achieved. Returns true the first time. */
	public boolean achieve(LifeGoal g) {
		if (achieved.add(g)) {
			active.remove(g);
			return true;
		}
		return false;
	}

	/** Average progress of active goals (achieved goals count as complete). */
	public float averageProgress(GoalProgressInputs in) {
		int n = active.size() + achieved.size();
		if (n == 0) {
			return 0f;
		}
		float sum = achieved.size();
		for (LifeGoal g : active) {
			sum += g.progress(in);
		}
		return sum / n;
	}

	/** Pick 1-2 goals that suit the villager's traits and personality. */
	public static Goals choose(Set<Trait> traits, Personality p, Random random) {
		Map<LifeGoal, Double> w = new EnumMap<>(LifeGoal.class);
		for (LifeGoal g : LifeGoal.values()) {
			w.put(g, 1.0);
		}
		if (traits.contains(Trait.AMBITIOUS)) {
			w.merge(LifeGoal.MASTER_CRAFT, 2.0, Double::sum);
			w.merge(LifeGoal.EARN_RESPECT, 2.0, Double::sum);
		}
		if (traits.contains(Trait.ROMANTIC)) {
			w.merge(LifeGoal.START_FAMILY, 3.0, Double::sum);
		}
		if (traits.contains(Trait.WANDERER)) {
			w.merge(LifeGoal.EXPLORE, 3.0, Double::sum);
		}
		if (traits.contains(Trait.GREEDY)) {
			w.merge(LifeGoal.GET_RICH, 3.0, Double::sum);
		}
		if (traits.contains(Trait.HOMEBODY)) {
			w.merge(LifeGoal.LIVE_PEACEFULLY, 2.5, Double::sum);
		}
		if (traits.contains(Trait.GOSSIP)) {
			w.merge(LifeGoal.MAKE_FRIENDS, 2.0, Double::sum);
		}
		if (traits.contains(Trait.GREEN_THUMB)) {
			w.merge(LifeGoal.MASTER_CRAFT, 1.0, Double::sum);
		}
		w.merge(LifeGoal.EXPLORE, Math.max(0, 1.0 * p.get(Axis.CURIOSITY)), Double::sum);
		w.merge(LifeGoal.MAKE_FRIENDS, Math.max(0, 1.0 * p.get(Axis.WARMTH)), Double::sum);
		w.merge(LifeGoal.MASTER_CRAFT, Math.max(0, 1.0 * p.get(Axis.DILIGENCE)), Double::sum);

		Goals goals = new Goals();
		int count = random.nextFloat() < 0.5f ? 1 : 2;
		for (int i = 0; i < count; i++) {
			double total = w.values().stream().mapToDouble(Double::doubleValue).sum();
			double r = random.nextDouble() * total;
			for (Map.Entry<LifeGoal, Double> e : w.entrySet()) {
				r -= e.getValue();
				if (r <= 0) {
					goals.active.add(e.getKey());
					w.put(e.getKey(), 0.0);
					break;
				}
			}
		}
		return goals;
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putString("active", String.join(",", active.stream().map(Enum::name).toList()));
		t.putString("achieved", String.join(",", achieved.stream().map(Enum::name).toList()));
		return t;
	}

	public static Goals fromNbt(NbtCompound t) {
		Goals g = new Goals();
		for (String s : t.getString("active").split(",")) {
			parse(s, g.active::add);
		}
		for (String s : t.getString("achieved").split(",")) {
			parse(s, g.achieved::add);
		}
		return g;
	}

	private static void parse(String s, java.util.function.Consumer<LifeGoal> sink) {
		if (s.isBlank()) {
			return;
		}
		try {
			sink.accept(LifeGoal.valueOf(s));
		} catch (IllegalArgumentException ignored) {
			// goal from another version
		}
	}
}
