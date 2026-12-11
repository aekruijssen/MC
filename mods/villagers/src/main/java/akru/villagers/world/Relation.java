package akru.villagers.world;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** How two villages stand with each other: like a relationship between villagers, but between villages. */
public final class Relation {
	public enum Status {
		PEACE("At peace"), TENSION("Tense"), EMBARGO("Embargo"), SKIRMISHES("Raiding each other"), WAR("At war");

		private final String displayName;

		Status(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public enum Treaty {
		TRADE("Trade agreement"), ALLIANCE("Alliance"), NON_AGGRESSION("Non-aggression pact"), MARRIAGE("Marriage between leading families");

		private final String displayName;

		Treaty(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	/** Something one village remembers about the other; weights fade but the line stays. */
	public static final class Memory {
		public String date;
		public String text;
		/** -1..1, how it colours their opinion now. */
		public float weight;

		public Memory() {
		}

		public Memory(String date, String text, float weight) {
			this.date = date;
			this.text = text;
			this.weight = weight;
		}
	}

	public static final int MAX_MEMORIES = 30;

	/** A war between the two: who started it, how it's going, and how tired each side is of it. */
	public static final class War {
		public int attacker;
		public String cause = "";
		public String started;
		public long startDay;
		/** -100..100: positive means the attacker is winning. */
		public float score;
		public float attackerExhaustion;
		public float defenderExhaustion;
		public int battles;
	}

	public int a;
	public int b;
	/** -100..100 */
	public float opinion;
	/** 0..100 */
	public float trust = 30;
	public Status status = Status.PEACE;
	public Set<Treaty> treaties = new LinkedHashSet<>();
	public List<Memory> memories = new ArrayList<>();
	/** Emeralds' worth of goods that have changed hands. */
	public double traded;
	/** Goods' worth this season, for the screens. */
	public double tradedThisSeason;
	@Nullable
	public String since;
	/** Set while they're at war. */
	@Nullable
	public War war;
	/** No new fighting before this day (after a war or a spell of raiding). */
	public long truceUntil = -1;
	/** If one is the other's vassal: the overlord's id. */
	@Nullable
	public Integer overlord;
	/** Raids either side has made on the other. */
	public int raids;
	/** Day a caravan was last seen on the way (in the game). */
	public long lastCaravan = -1000;

	/** The vassal, if one is the other's overlord. */
	@Nullable
	public Integer vassal() {
		return overlord == null ? null : other(overlord);
	}

	public boolean fighting() {
		return status == Status.SKIRMISHES || status == Status.WAR;
	}

	public boolean joins(int x, int y) {
		return (a == x && b == y) || (a == y && b == x);
	}

	public int other(int v) {
		return v == a ? b : a;
	}

	public boolean has(Treaty t) {
		return treaties.contains(t);
	}

	public void remember(String date, String text, float weight) {
		memories.add(new Memory(date, text, weight));
		while (memories.size() > MAX_MEMORIES) {
			memories.remove(0);
		}
	}

	/** The memories' pull on opinion now. */
	public float memoryEffect() {
		float sum = 0;
		for (Memory m : memories) {
			sum += m.weight * 25;
		}
		return Math.max(-50, Math.min(50, sum));
	}

	/** Memories fade (to a tenth of their weight at most a season at a time). */
	public void fade(float factor) {
		for (Memory m : memories) {
			m.weight *= factor;
		}
	}
}
