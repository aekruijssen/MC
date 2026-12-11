package akru.villagers.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Regions are clusters of villages joined by easy ways: mountains, seas and long distances divide
 * them. They keep their ids and names as the map grows (a cluster takes the name of the old region it
 * overlaps most). Pure.
 */
public final class Regions {
	/** Ways harder than this many times their length divide regions. */
	public static final double MAX_COST_RATIO = 2.0;
	public static final double MAX_DISTANCE = 900;

	private Regions() {
	}

	public static void update(WorldState w, Map<Integer, Site> sites, String today) {
		w.regionsStale = false;
		Map<Integer, Integer> parent = new HashMap<>();
		for (int v : w.nodes.keySet()) {
			parent.put(v, v);
		}
		for (Edge e : w.edges) {
			if (e.passable && !"by sea".equals(e.route) && e.distance <= MAX_DISTANCE && e.cost <= e.distance * MAX_COST_RATIO
					&& parent.containsKey(e.a) && parent.containsKey(e.b)) {
				union(parent, e.a, e.b);
			}
		}
		Map<Integer, List<Integer>> clusters = new HashMap<>();
		for (int v : w.nodes.keySet()) {
			clusters.computeIfAbsent(find(parent, v), k -> new ArrayList<>()).add(v);
		}
		List<Region> next = new ArrayList<>();
		Set<Integer> taken = new HashSet<>();
		List<List<Integer>> ordered = new ArrayList<>(clusters.values());
		ordered.sort((a, b) -> b.size() - a.size());
		for (List<Integer> members : ordered) {
			members.sort(Integer::compare);
			Region best = null;
			int overlap = 0;
			for (Region old : w.regions) {
				if (taken.contains(old.id)) {
					continue;
				}
				int o = 0;
				for (int v : members) {
					o += old.villages.contains(v) ? 1 : 0;
				}
				if (o > overlap) {
					overlap = o;
					best = old;
				}
			}
			Region r;
			if (best != null) {
				r = best;
				Set<Integer> added = new HashSet<>(members);
				added.removeAll(r.villages);
				for (int v : added) {
					r.history.add(today + "  " + WorldSim.name(sites, v) + " became part of " + r.name + ".");
				}
			} else {
				r = new Region();
				r.id = w.nextRegion++;
				r.recorded = today;
				r.villages = members;
				Set<String> names = new HashSet<>();
				w.regions.forEach(o -> names.add(o.name));
				next.forEach(o -> names.add(o.name));
				r.name = name(w, members, sites, names);
				r.description = describe(w, members);
				r.history.add(today + "  " + r.name + " was first recorded.");
				w.addChronicle(today + "  " + r.name + " was first recorded (" + members.size() + " village" + (members.size() == 1 ? "" : "s") + ").");
			}
			// a name given in a state file wins
			for (int v : members) {
				String given = w.regionNames.remove(v);
				if (given != null && !given.equals(r.name)) {
					String old = r.name;
					r.name = given;
					List<String> history = w.regionHistory.remove(given);
					if (history != null) {
						r.history = new ArrayList<>(history);
					}
					if (best != null) {
						r.history.add(today + "  " + old + " came to be called " + given + ".");
					}
				}
			}
			r.villages = new ArrayList<>(members);
			r.description = describe(w, members);
			taken.add(r.id);
			next.add(r);
			for (int v : members) {
				w.nodes.get(v).region = r.id;
			}
		}
		w.regions = next;
	}

	/** Named for its biggest village and its land: "the Kestrel Valley", "the Duneholm Coast". */
	static String name(WorldState w, List<Integer> members, Map<Integer, Site> sites, Set<String> taken) {
		Site biggest = null;
		for (int v : members) {
			Site s = sites.get(v);
			if (s != null && (biggest == null || s.population > biggest.population)) {
				biggest = s;
			}
		}
		String root = biggest == null ? "Nameless" : root(biggest.name);
		String land = switch (feature(w, members)) {
			case "river" -> "Valley";
			case "coast" -> "Coast";
			case "mountain" -> "Highlands";
			case "forest" -> "Woods";
			default -> members.size() == 1 ? "Reach" : "Lands";
		};
		String name = "the " + root + " " + land;
		int i = 2;
		String n = name;
		while (taken.contains(n)) {
			n = name + " " + roman(i++);
		}
		return n;
	}

	static String root(String villageName) {
		String first = villageName.split("[ \\-]")[0];
		return first.isEmpty() ? villageName : first;
	}

	/** What the region's ways mostly cross. */
	static String feature(WorldState w, List<Integer> members) {
		double river = 0;
		double mountain = 0;
		double forest = 0;
		int n = 0;
		boolean coast = false;
		for (int v : members) {
			WorldState.Node node = w.nodes.get(v);
			coast |= node != null && node.coastal;
		}
		for (Edge e : w.edges) {
			if (members.contains(e.a) && members.contains(e.b)) {
				river += e.river;
				mountain += e.mountain;
				forest += e.forest;
				n++;
			}
		}
		if (n > 0 && river / n > 0.25) {
			return "river";
		}
		if (coast) {
			return "coast";
		}
		if (n > 0 && mountain / n > 0.2) {
			return "mountain";
		}
		if (n > 0 && forest / n > 0.35) {
			return "forest";
		}
		return "land";
	}

	static String describe(WorldState w, List<Integer> members) {
		return members.size() + " village" + (members.size() == 1 ? "" : "s") + switch (feature(w, members)) {
			case "river" -> " along a river";
			case "coast" -> " by the sea";
			case "mountain" -> " in the hills";
			case "forest" -> " in the woods";
			default -> "";
		};
	}

	private static String roman(int i) {
		return switch (i) {
			case 2 -> "II";
			case 3 -> "III";
			case 4 -> "IV";
			case 5 -> "V";
			default -> String.valueOf(i);
		};
	}

	private static int find(Map<Integer, Integer> p, int v) {
		while (p.get(v) != v) {
			p.put(v, p.get(p.get(v)));
			v = p.get(v);
		}
		return v;
	}

	private static void union(Map<Integer, Integer> p, int a, int b) {
		int ra = find(p, a);
		int rb = find(p, b);
		if (ra != rb) {
			p.put(Math.max(ra, rb), Math.min(ra, rb));
		}
	}
}
