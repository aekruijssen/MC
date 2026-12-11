package akru.villagers.state;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A saved or hand-written state of the world: villages, the people in them (living and dead),
 * their families, pasts, relationships, memories and knowledge. Written by
 * {@code /villagers state export}, read by {@code /villagers state load}, and produced by the
 * history generator ({@code /villagers state generate}).
 *
 * <p>Dates are {@code YearSeasonDay} strings like {@code "22Sp17"}. People refer to each other by
 * {@link Person#key}, which only has to be unique within the file. Everything optional can be left
 * out; missing personalities, traits and goals are generated.
 */
public final class Scenario {
	public static final int FORMAT_VERSION = 1;

	public int version = FORMAT_VERSION;
	public String name = "";
	public String description = "";
	/** Today's date when the state was made (informational; the calendar isn't changed). */
	public String date;
	public List<ScenarioVillage> villages = new ArrayList<>();
	/**
	 * How the villages stand with each other (opinion, trust, agreements, memories, wars, vassals),
	 * region names and the world's history: see {@link akru.villagers.world.WorldSection}.
	 */
	public JsonObject world;

	public static final class ScenarioVillage {
		public String key;
		/**
		 * Which village in the world this is. A number binds to that village id; otherwise the
		 * nearest village to the player that isn't bound yet is used.
		 */
		public Integer bindVillage;
		/**
		 * Where the village is, in blocks east ({@code x}) and south ({@code z}) of where the state is
		 * loaded. The village there is used, or if there's none, one is made (with a bell). For
		 * self-contained test states: two villages at war, a harbour across the sea, and so on.
		 */
		public Offset at;
		public String name;
		public String culture;
		public String founded;
		/** History before observation (generated or written by hand), dated lines oldest first ("12Sp3  Oakbury was founded."). */
		public List<String> past = new ArrayList<>();
		/** The observed chronicle (written by export; replaces the village's chronicle on load if not empty). */
		public List<String> chronicle = new ArrayList<>();
		/** Year number -> living population at the start of that year. */
		public Map<String, Integer> population = new LinkedHashMap<>();
		/**
		 * Customs, faiths, government and its history, laws, guilds and factions, establishments,
		 * holidays, the events that shaped the village, and its politics. People are person keys.
		 * Replaces the village's society on load if present.
		 */
		public akru.villagers.village.society.Society society;
		/** The village stores and treasury (replaces the village's on load if present). Land and buildings belong to the world and aren't carried. */
		public akru.villagers.village.economy.Economy economy;
		/** The village's arms (replaces them on load if present). */
		public akru.villagers.village.Heraldry heraldry;
		/**
		 * What the village is building, and how far along (replaces its project on load if present).
		 * With every material in ({@code needs} all 0, {@code emeralds} 0) and {@code work} near
		 * {@code workNeeded}, it gets finished within a day or two.
		 */
		public akru.villagers.village.build.Project project;
		public List<Person> people = new ArrayList<>();
	}

	public static final class Offset {
		public int x;
		public int z;
	}

	public static final class Person {
		public String key;
		/** Bind to this existing profile (export writes it; generated history uses it for living villagers). */
		public String profile;
		public String given;
		public String family;
		public String nickname;
		/** "alive" (default), "dead" or "moved_away". */
		public String status;
		public String born;
		public String died;
		public String deathCause;
		public String profession;
		public String specialisation;
		/** Key of the faith they follow (in their village's society). */
		public String faith;
		/** Keys of their parents (up to two). Family ties are derived from these. */
		public List<String> parents = new ArrayList<>();
		/** Key of their partner, if any. Co-parents are partners unless this says otherwise. */
		public String partner;
		public List<String> traits;
		/** Axis name -> -1..1 (boldness, warmth, diligence, curiosity, temper). */
		public Map<String, Float> personality;
		/** Skill id -> 0..100. */
		public Map<String, Float> skills;
		public List<String> goals;
		public List<String> achievedGoals;
		public List<Relation> relationships = new ArrayList<>();
		public List<MemoryEntry> memories = new ArrayList<>();
		public List<FactEntry> knowledge = new ArrayList<>();
		/** Life before observation (generated or hand-written), dated lines oldest first. */
		public List<String> past = new ArrayList<>();
		/** Observed life history (written by export; replaces it on load if not empty). */
		public List<String> history = new ArrayList<>();

		public boolean isAlive() {
			return status == null || status.equalsIgnoreCase("alive");
		}
	}

	public static final class Relation {
		/** Person key (or a player's UUID). */
		public String to;
		public String name;
		public float affinity;
		public float trust = 30f;
		public float familiarity;
		public List<String> tags = new ArrayList<>();
	}

	public static final class MemoryEntry {
		public String type;
		/** Person key it's about (optional). */
		public String about;
		public String date;
		public String text;
		public Float weight;
	}

	public static final class FactEntry {
		public String kind;
		public String key;
		public String text;
		public String date;
		public String heardFrom;
	}
}
