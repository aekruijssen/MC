package akru.villagers.villager.goals;

import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** A villager's life goals (chosen when they become a Teenager) and which they've achieved. */
public final class Goals {
	private final List<LifeGoal> active = new ArrayList<>();
	private final EnumSet<LifeGoal> achieved = EnumSet.noneOf(LifeGoal.class);
	/** Extra progress earned outside the measured inputs (e.g. from fulfilled requests). */
	private final Map<LifeGoal, Float> bonus = new EnumMap<>(LifeGoal.class);
	/** Who or what the villager seeks justice against (for {@link LifeGoal#SEEK_JUSTICE}). */
	@Nullable
	public Justice justice;
	/** The open request to players, if any. */
	@Nullable
	public Request request;
	/** No new request before this time. */
	@Nullable
	public CalendarInstant nextRequestAfter;

	/**
	 * A wrong to be put right. {@code target} is "player:&lt;uuid&gt;" or "mob:&lt;entity type id&gt;";
	 * {@code kills} counts how many of those monsters have died near the villager since.
	 */
	public record Justice(String target, String targetName, String forName, int kills) {
		public static final int KILLS_NEEDED = 5;

		public boolean againstPlayer() {
			return target.startsWith("player:");
		}

		@Nullable
		public UUID playerId() {
			if (!againstPlayer()) {
				return null;
			}
			try {
				return UUID.fromString(target.substring("player:".length()));
			} catch (IllegalArgumentException e) {
				return null;
			}
		}

		@Nullable
		public String mobType() {
			return target.startsWith("mob:") ? target.substring("mob:".length()) : null;
		}

		public Justice withKill() {
			return new Justice(target, targetName, forName, kills + 1);
		}

		/** Progress 0..1. Against a player it follows how the villager now feels about them. */
		public float progress(float affinityTowardPlayer, boolean grudgeHolder) {
			if (againstPlayer()) {
				float needed = grudgeHolder ? 50f : 20f;
				return Math.max(0f, Math.min(1f, (affinityTowardPlayer + 30f) / (needed + 30f)));
			}
			return Math.min(1f, kills / (float) KILLS_NEEDED);
		}
	}

	public String describe(LifeGoal g) {
		if (g == LifeGoal.SEEK_JUSTICE && justice != null) {
			return "Seek justice for " + justice.forName() + " (" + (justice.againstPlayer() ? "against " : "against the ") + justice.targetName() + ")";
		}
		return g.displayName();
	}

	/** Start seeking justice (replaces an older grievance). Returns false if already pursuing this one. */
	public boolean seekJustice(Justice j) {
		if (justice != null && justice.target().equals(j.target()) && active.contains(LifeGoal.SEEK_JUSTICE)) {
			return false;
		}
		justice = j;
		achieved.remove(LifeGoal.SEEK_JUSTICE);
		if (!active.contains(LifeGoal.SEEK_JUSTICE)) {
			active.add(0, LifeGoal.SEEK_JUSTICE);
		}
		return true;
	}

	public void addBonus(LifeGoal g, float amount) {
		bonus.merge(g, amount, Float::sum);
	}

	/** Progress of one goal including bonus progress, 0..1. */
	public float progress(LifeGoal g, GoalProgressInputs in) {
		if (achieved.contains(g)) {
			return 1f;
		}
		return Math.max(0f, Math.min(1f, g.progress(in) + bonus.getOrDefault(g, 0f)));
	}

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
			bonus.remove(g);
			if (request != null && request.goal == g) {
				request = null;
			}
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
			sum += progress(g, in);
		}
		return sum / n;
	}

	/** Pick 1-2 goals that suit the villager's traits and personality. */
	public static Goals choose(Set<Trait> traits, Personality p, Random random) {
		Map<LifeGoal, Double> w = new EnumMap<>(LifeGoal.class);
		for (LifeGoal g : LifeGoal.values()) {
			if (g.isChosen()) {
				w.put(g, 1.0);
			}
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
		NbtCompound b = new NbtCompound();
		bonus.forEach((g, v) -> b.putFloat(g.name(), v));
		t.put("bonus", b);
		if (justice != null) {
			NbtCompound j = new NbtCompound();
			j.putString("target", justice.target());
			j.putString("targetName", justice.targetName());
			j.putString("for", justice.forName());
			j.putInt("kills", justice.kills());
			t.put("justice", j);
		}
		if (request != null) {
			t.put("request", request.toNbt());
		}
		if (nextRequestAfter != null) {
			t.put("nextRequest", VillagerProfile.instantToNbt(nextRequestAfter));
		}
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
		NbtCompound b = t.getCompound("bonus");
		for (String k : b.getKeys()) {
			parse(k, goal -> g.bonus.put(goal, b.getFloat(k)));
		}
		if (t.contains("justice")) {
			NbtCompound j = t.getCompound("justice");
			g.justice = new Justice(j.getString("target"), j.getString("targetName"), j.getString("for"), j.getInt("kills"));
		}
		if (t.contains("request")) {
			g.request = Request.fromNbt(t.getCompound("request"));
		}
		if (t.contains("nextRequest")) {
			g.nextRequestAfter = VillagerProfile.instantFromNbt(t.getCompound("nextRequest"));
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
