package akru.villagers.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

/**
 * The {@code world} section of a state file: how villages stand with each other (with their wars,
 * vassals and memories), the names of regions, and the world's history. Villages are named by their
 * keys in the file. Ways between villages aren't stored: they come from the land. Pure.
 */
public final class WorldSection {
	public static final class Rel {
		public String a;
		public String b;
		public String status;
		public float opinion;
		public float trust = 30;
		public List<String> treaties = new ArrayList<>();
		public List<Relation.Memory> memories = new ArrayList<>();
		public double traded;
		@Nullable
		public String since;
		/** Key of the overlord, if one is the other's vassal. */
		@Nullable
		public String overlord;
		@Nullable
		public War war;
		/** Days of truce left. */
		public int truceDays;
		public int raids;
	}

	public static final class War {
		public String attacker;
		public String cause = "";
		public String started;
		public float score;
		public float attackerExhaustion;
		public float defenderExhaustion;
		public int battles;
	}

	public static final class RegionEntry {
		public String name;
		public List<String> villages = new ArrayList<>();
		public List<String> history = new ArrayList<>();
	}

	public List<Rel> relations = new ArrayList<>();
	public List<RegionEntry> regions = new ArrayList<>();
	public List<String> chronicle = new ArrayList<>();

	public static WorldSection fromJson(@Nullable JsonElement json) {
		WorldSection s = json == null ? null : WorldState.GSON.fromJson(json, WorldSection.class);
		if (s == null) {
			s = new WorldSection();
		}
		if (s.relations == null) s.relations = new ArrayList<>();
		if (s.regions == null) s.regions = new ArrayList<>();
		if (s.chronicle == null) s.chronicle = new ArrayList<>();
		return s;
	}

	public JsonObject toJson() {
		return WorldState.GSON.toJsonTree(this).getAsJsonObject();
	}

	/**
	 * The world as a state file section.
	 *
	 * @param keyOf the file key of a village id, or null to leave the village out
	 */
	public static WorldSection export(WorldState w, Function<Integer, String> keyOf, long today, boolean withChronicle) {
		WorldSection s = new WorldSection();
		for (Relation r : w.relations) {
			String a = keyOf.apply(r.a);
			String b = keyOf.apply(r.b);
			if (a == null || b == null) {
				continue;
			}
			Rel x = new Rel();
			x.a = a;
			x.b = b;
			x.status = r.status.name();
			x.opinion = r.opinion;
			x.trust = r.trust;
			r.treaties.forEach(t -> x.treaties.add(t.name()));
			r.memories.forEach(m -> x.memories.add(new Relation.Memory(m.date, m.text, m.weight)));
			x.traded = r.traded;
			x.since = r.since;
			x.overlord = r.overlord == null ? null : keyOf.apply(r.overlord);
			x.truceDays = (int) Math.max(0, r.truceUntil - today);
			x.raids = r.raids;
			if (r.war != null) {
				War war = new War();
				war.attacker = keyOf.apply(r.war.attacker);
				war.cause = r.war.cause;
				war.started = r.war.started;
				war.score = r.war.score;
				war.attackerExhaustion = r.war.attackerExhaustion;
				war.defenderExhaustion = r.war.defenderExhaustion;
				war.battles = r.war.battles;
				x.war = war;
			}
			s.relations.add(x);
		}
		for (Region r : w.regions) {
			RegionEntry e = new RegionEntry();
			e.name = r.name;
			for (int v : r.villages) {
				String k = keyOf.apply(v);
				if (k != null) {
					e.villages.add(k);
				}
			}
			e.history.addAll(r.history);
			if (!e.villages.isEmpty()) {
				s.regions.add(e);
			}
		}
		if (withChronicle) {
			s.chronicle.addAll(w.chronicle);
		}
		return s;
	}

	/**
	 * Puts the section into the world. Returns notes about anything skipped.
	 *
	 * @param villageOf the village id for a file key, or null if it wasn't bound
	 */
	public List<String> apply(WorldState w, Function<String, Integer> villageOf, long today) {
		List<String> notes = new ArrayList<>();
		for (Rel x : relations) {
			Integer a = x.a == null ? null : villageOf.apply(x.a);
			Integer b = x.b == null ? null : villageOf.apply(x.b);
			if (a == null || b == null || a.equals(b)) {
				notes.add("World: skipped relations between " + x.a + " and " + x.b + " (village not found).");
				continue;
			}
			Relation r = w.relationOrNew(a, b, x.since == null ? "" : x.since);
			r.status = parse(Relation.Status.class, x.status, Relation.Status.PEACE);
			r.opinion = WorldSim.clamp(x.opinion, -100, 100);
			r.trust = WorldSim.clamp(x.trust, 0, 100);
			r.treaties = new LinkedHashSet<>();
			if (x.treaties != null) {
				for (String t : x.treaties) {
					Relation.Treaty treaty = parse(Relation.Treaty.class, t, null);
					if (treaty != null) {
						r.treaties.add(treaty);
					}
				}
			}
			r.memories = new ArrayList<>();
			if (x.memories != null) {
				for (Relation.Memory m : x.memories) {
					if (m != null && m.text != null) {
						r.remember(m.date == null ? "" : m.date, m.text, m.weight);
					}
				}
			}
			r.traded = Math.max(0, x.traded);
			r.overlord = x.overlord == null ? null : villageOf.apply(x.overlord);
			if (r.overlord != null && !r.overlord.equals(a) && !r.overlord.equals(b)) {
				r.overlord = null;
			}
			r.truceUntil = x.truceDays > 0 ? today + x.truceDays : -1;
			r.raids = Math.max(0, x.raids);
			r.war = null;
			if (x.war != null) {
				Integer attacker = x.war.attacker == null ? null : villageOf.apply(x.war.attacker);
				if (attacker != null && (attacker.equals(a) || attacker.equals(b))) {
					Relation.War war = new Relation.War();
					war.attacker = attacker;
					war.cause = x.war.cause == null ? "" : x.war.cause;
					war.started = x.war.started;
					war.startDay = today;
					war.score = WorldSim.clamp(x.war.score, -100, 100);
					war.attackerExhaustion = Math.max(0, x.war.attackerExhaustion);
					war.defenderExhaustion = Math.max(0, x.war.defenderExhaustion);
					war.battles = Math.max(0, x.war.battles);
					r.war = war;
					r.status = Relation.Status.WAR;
				}
			}
			if (r.status == Relation.Status.WAR && r.war == null) {
				r.status = Relation.Status.SKIRMISHES; // a war needs someone who started it
			}
			Edge e = w.edge(a, b);
			if (e != null && !e.known) {
				e.known = true;
				e.how = "remembered";
			}
		}
		for (RegionEntry e : regions) {
			if (e.name == null || e.name.isBlank()) {
				continue;
			}
			for (String k : e.villages) {
				Integer v = villageOf.apply(k);
				if (v != null) {
					w.regionNames.put(v, e.name);
					if (e.history != null && !e.history.isEmpty()) {
						w.regionHistory.put(e.name, new ArrayList<>(e.history));
					}
				}
			}
		}
		for (String line : chronicle) {
			w.addChronicle(line);
		}
		w.regionsStale = true;
		w.reindex();
		return notes;
	}

	private static <E extends Enum<E>> E parse(Class<E> type, @Nullable String name, @Nullable E fallback) {
		if (name == null) {
			return fallback;
		}
		try {
			return Enum.valueOf(type, name.trim().toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}
}
