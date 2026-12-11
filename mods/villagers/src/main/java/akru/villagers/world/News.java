package akru.villagers.world;

import java.util.Iterator;
import java.util.Map;

/** News travels village to village along known ways, at the speed of travellers, and fades after a few hops. */
public final class News {
	public static final int MAX_HOPS = 3;
	public static final int MAX_NEWS = 200;
	public static final int MAX_AGE_DAYS = 120;

	private News() {
	}

	public static void post(WorldState w, int from, String text, String date, long day) {
		WorldState.News n = new WorldState.News();
		n.from = from;
		n.text = text;
		n.date = date;
		n.heard.add(from);
		n.posted = day;
		schedule(w, n, from, day);
		w.news.add(n);
		while (w.news.size() > MAX_NEWS) {
			w.news.remove(0);
		}
	}

	private static void schedule(WorldState w, WorldState.News n, int at, long day) {
		for (Edge e : w.edgesOf(at)) {
			int next = e.other(at);
			if (e.known && e.passable && !n.heard.contains(next)) {
				n.arriving.merge(next, day + e.travelDays(), Math::min);
			}
		}
	}

	public static void spread(WorldState w, Map<Integer, Site> sites, long day, String today) {
		for (Iterator<WorldState.News> it = w.news.iterator(); it.hasNext(); ) {
			WorldState.News n = it.next();
			boolean any = false;
			for (Map.Entry<Integer, Long> a : new java.util.ArrayList<>(n.arriving.entrySet())) {
				if (a.getValue() > day) {
					continue;
				}
				n.arriving.remove(a.getKey());
				if (n.heard.contains(a.getKey())) {
					continue;
				}
				n.heard.add(a.getKey());
				any = true;
				Site to = sites.get(a.getKey());
				if (to != null) {
					to.chronicle.accept(today + "  News from " + WorldSim.name(sites, n.from) + " (" + n.date + "): " + n.text);
				}
				if (n.heard.size() - 1 < MAX_HOPS * 4 && hops(w, n.from, a.getKey()) < MAX_HOPS) {
					schedule(w, n, a.getKey(), day);
				}
			}
			n.hops += any ? 1 : 0;
			if (n.arriving.isEmpty() || day - n.posted > MAX_AGE_DAYS) {
				it.remove();
			}
		}
	}

	/** Shortest number of known hops between two villages (capped). */
	static int hops(WorldState w, int from, int to) {
		java.util.Map<Integer, Integer> dist = new java.util.HashMap<>();
		java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
		dist.put(from, 0);
		q.add(from);
		while (!q.isEmpty()) {
			int v = q.poll();
			if (v == to) {
				return dist.get(v);
			}
			if (dist.get(v) >= MAX_HOPS) {
				continue;
			}
			for (Edge e : w.edgesOf(v)) {
				int o = e.other(v);
				if (e.known && e.passable && !dist.containsKey(o)) {
					dist.put(o, dist.get(v) + 1);
					q.add(o);
				}
			}
		}
		return MAX_HOPS;
	}
}
