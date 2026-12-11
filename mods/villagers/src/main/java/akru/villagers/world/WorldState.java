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
		@Nullable
		public Integer region;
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

	public Map<Integer, Node> nodes = new TreeMap<>();
	public List<Edge> edges = new ArrayList<>();
	public List<Relation> relations = new ArrayList<>();
	public List<Region> regions = new ArrayList<>();
	public List<News> news = new ArrayList<>();
	public List<String> chronicle = new ArrayList<>();
	/** How many of each village's society events have already gone out as news. */
	public Map<Integer, Integer> eventsSeen = new TreeMap<>();
	public int nextRegion = 1;
	public long lastDay = -1;
	/** Set when the map changed, so regions are worked out again. */
	public boolean regionsStale = true;

	@Nullable
	public Edge edge(int a, int b) {
		for (Edge e : edges) {
			if (e.joins(a, b)) {
				return e;
			}
		}
		return null;
	}

	public boolean known(int a, int b) {
		Edge e = edge(a, b);
		return e != null && e.known;
	}

	@Nullable
	public Relation relation(int a, int b) {
		for (Relation r : relations) {
			if (r.joins(a, b)) {
				return r;
			}
		}
		return null;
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
		List<Edge> out = new ArrayList<>();
		for (Edge e : edges) {
			if (e.a == v || e.b == v) {
				out.add(e);
			}
		}
		return out;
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
		if (w.chronicle == null) w.chronicle = new ArrayList<>();
		if (w.eventsSeen == null) w.eventsSeen = new TreeMap<>();
		w.relations.removeIf(r -> r == null);
		for (Relation r : w.relations) {
			if (r.status == null) r.status = Relation.Status.PEACE;
			if (r.treaties == null) r.treaties = new java.util.LinkedHashSet<>();
			r.treaties.remove(null);
			if (r.memories == null) r.memories = new ArrayList<>();
		}
		return w;
	}
}
