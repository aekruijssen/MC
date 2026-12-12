package akru.villagers.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The world above the villages: where they are, the ways between them, what they know of each
 * other, how they stand, the regions they form, news on the road, and the world's own history.
 * Plain data, saved as JSON with the world.
 */
public final class WorldState {
	public static final Gson GSON = new GsonBuilder().registerTypeAdapterFactory(akru.villagers.village.society.LenientEnums.INSTANCE).create();
	public static final int MAX_CHRONICLE = 1000;

	/** A village on the map. */
	public static final class Node {
		public int village;
		public String dimension = "minecraft:overworld";
		public int x;
		public int z;
		public boolean coastal;
		/** It has built a dock. */
		public boolean harbour;
		@Nullable
		public Integer region;

		/** It has boats: it's on the coast, or has a dock (on a river or lake, say). */
		public boolean boats() {
			return coastal || harbour;
		}
	}

	/** News travelling from village to village. */
	public static final class News {
		public int from;
		public String text;
		public String date;
		/** Villages that have heard it, and the day it reaches each next one. */
		public List<Integer> heard = new ArrayList<>();
		public Map<Integer, Long> arriving = new TreeMap<>();
		public int hops;
		public long posted;
	}

	/** A village that's gone: where its ruins stand, and its story. */
	public static final class Ruin {
		public String name = "";
		public String dimension = "minecraft:overworld";
		public int x;
		public int z;
		/** How it came to its end ("raiders from Brook burnt it"). */
		public String fate = "";
		public int yearsAgo;
		/** The village nearest it, whose people remember it. */
		public int near;
		/** Its ruins are in the world (or it was a real village that fell). */
		public boolean built;
		/** The building style of its ruins. */
		public String style = "";
	}

	public Map<Integer, Node> nodes = new TreeMap<>();
	/** Villages that are gone, and where their ruins stand. */
	public List<Ruin> ruins = new ArrayList<>();
	public List<Edge> edges = new ArrayList<>();
	public List<Relation> relations = new ArrayList<>();
	public List<Region> regions = new ArrayList<>();
	/** Realms of a capital and the villages that owe it fealty. */
	public List<Kingdom> kingdoms = new ArrayList<>();
	public List<News> news = new ArrayList<>();
	public List<String> chronicle = new ArrayList<>();
	/** How many of each village's society events have already gone out as news. */
	public Map<Integer, Integer> eventsSeen = new TreeMap<>();
	/** Region names from a state file, by village, used the next time regions are drawn. */
	public Map<Integer, String> regionNames = new TreeMap<>();
	/** Region histories from a state file, by region name. */
	public Map<String, List<String>> regionHistory = new TreeMap<>();
	public int nextRegion = 1;
	public long lastDay = -1;
	/** Set when the map changed, so regions are worked out again. */
	public boolean regionsStale = true;
	/** Word of what players did, on its way between villages. */
	public List<akru.villagers.player.Reputation.Word> word = new ArrayList<>();

	// lookups, rebuilt when the lists change size (they're only ever added to or removed from)
	private transient Map<Long, Edge> edgeIndex;
	private transient Map<Integer, List<Edge>> adjacency;
	private transient int edgesIndexed = -1;
	private transient Map<Long, Relation> relationIndex;
	private transient int relationsIndexed = -1;

	static long key(int a, int b) {
		return ((long) Math.min(a, b) << 32) | (Math.max(a, b) & 0xffffffffL);
	}

	private void indexEdges() {
		if (edgeIndex != null && edgesIndexed == edges.size()) {
			return;
		}
		edgeIndex = new java.util.HashMap<>();
		adjacency = new java.util.HashMap<>();
		for (Edge e : edges) {
			edgeIndex.put(key(e.a, e.b), e);
			adjacency.computeIfAbsent(e.a, k -> new ArrayList<>()).add(e);
			adjacency.computeIfAbsent(e.b, k -> new ArrayList<>()).add(e);
		}
		edgesIndexed = edges.size();
	}

	private void indexRelations() {
		if (relationIndex != null && relationsIndexed == relations.size()) {
			return;
		}
		relationIndex = new java.util.HashMap<>();
		for (Relation r : relations) {
			relationIndex.put(key(r.a, r.b), r);
		}
		relationsIndexed = relations.size();
	}

	/** Forget the lookups (after changing the lists other than by adding or removing). */
	public void reindex() {
		edgeIndex = null;
		relationIndex = null;
	}

	@Nullable
	public Edge edge(int a, int b) {
		indexEdges();
		return edgeIndex.get(key(a, b));
	}

	public boolean known(int a, int b) {
		Edge e = edge(a, b);
		return e != null && e.known;
	}

	@Nullable
	public Relation relation(int a, int b) {
		indexRelations();
		return relationIndex.get(key(a, b));
	}

	public Relation relationOrNew(int a, int b, String today) {
		Relation r = relation(a, b);
		if (r == null) {
			r = new Relation();
			r.a = Math.min(a, b);
			r.b = Math.max(a, b);
			r.since = today;
			relations.add(r);
		}
		return r;
	}

	public List<Edge> edgesOf(int v) {
		indexEdges();
		return new ArrayList<>(adjacency.getOrDefault(v, List.of()));
	}

	public List<Relation> relationsOf(int v) {
		List<Relation> out = new ArrayList<>();
		for (Relation r : relations) {
			if (r.a == v || r.b == v) {
				out.add(r);
			}
		}
		return out;
	}

	@Nullable
	public Region region(int id) {
		for (Region r : regions) {
			if (r.id == id) {
				return r;
			}
		}
		return null;
	}

	@Nullable
	public Region regionOf(int village) {
		Node n = nodes.get(village);
		return n == null || n.region == null ? null : region(n.region);
	}

	public void addChronicle(String line) {
		chronicle.add(line);
		while (chronicle.size() > MAX_CHRONICLE) {
			chronicle.remove(0);
		}
	}

	/** Forget a village that's gone. */
	public void remove(int village) {
		nodes.remove(village);
		edges.removeIf(e -> e.a == village || e.b == village);
		relations.removeIf(r -> r.a == village || r.b == village);
		eventsSeen.remove(village);
		reindex();
		regionsStale = true;
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	public static WorldState fromJson(String json) {
		WorldState w = GSON.fromJson(json, WorldState.class);
		if (w == null) {
			return new WorldState();
		}
		if (w.nodes == null) w.nodes = new TreeMap<>();
		if (w.edges == null) w.edges = new ArrayList<>();
		if (w.relations == null) w.relations = new ArrayList<>();
		if (w.regions == null) w.regions = new ArrayList<>();
		if (w.news == null) w.news = new ArrayList<>();
		if (w.kingdoms == null) w.kingdoms = new ArrayList<>();
		for (Kingdom k : w.kingdoms) {
			if (k.rulers == null) k.rulers = new ArrayList<>();
			if (k.ruler == null) k.ruler = "";
			if (k.rulerTitle == null) k.rulerTitle = "";
			if (k.reignSince == null) k.reignSince = "";
			if (k.taxRate <= 0) k.taxRate = Kingdoms.TAX;
		}
		if (w.ruins == null) w.ruins = new ArrayList<>();
		if (w.chronicle == null) w.chronicle = new ArrayList<>();
		if (w.eventsSeen == null) w.eventsSeen = new TreeMap<>();
		if (w.regionNames == null) w.regionNames = new TreeMap<>();
		if (w.regionHistory == null) w.regionHistory = new TreeMap<>();
		if (w.word == null) w.word = new ArrayList<>();
		w.word.removeIf(x -> x == null || x.player == null);
		w.relations.removeIf(r -> r == null);
		w.edges.removeIf(e -> e == null);
		for (Relation r : w.relations) {
			if (r.status == null) r.status = Relation.Status.PEACE;
			if (r.treaties == null) r.treaties = new java.util.LinkedHashSet<>();
			r.treaties.remove(null);
			if (r.memories == null) r.memories = new ArrayList<>();
		}
		return w;
	}
}
