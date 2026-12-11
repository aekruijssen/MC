package akru.villagers.villager;

import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Family trees from profiles' parent links: ancestors, descendants, siblings, partners, family names. */
public final class FamilyTree {
	private FamilyTree() {
	}

	/** One person in a tree, {@code depth} generations away (1 = parents/children). */
	public record Entry(int depth, String relation, VillagerProfile person) {
	}

	public static Map<UUID, List<VillagerProfile>> childrenIndex(Collection<VillagerProfile> all) {
		Map<UUID, List<VillagerProfile>> index = new HashMap<>();
		for (VillagerProfile p : all) {
			for (UUID parent : p.parents) {
				index.computeIfAbsent(parent, k -> new ArrayList<>()).add(p);
			}
		}
		for (List<VillagerProfile> kids : index.values()) {
			kids.sort(Comparator.comparingDouble(k -> k.birth.asSeasons()));
		}
		return index;
	}

	/** Parents, then each parent's parents, indented, up to {@code generations} back. */
	public static List<Entry> ancestors(VillagerProfile p, Function<UUID, VillagerProfile> lookup, int generations) {
		List<Entry> out = new ArrayList<>();
		ancestors(p, lookup, 1, generations, out, new LinkedHashSet<>());
		return out;
	}

	private static void ancestors(VillagerProfile p, Function<UUID, VillagerProfile> lookup, int depth, int max, List<Entry> out, Set<UUID> seen) {
		if (depth > max) {
			return;
		}
		for (UUID id : p.parents) {
			VillagerProfile parent = lookup.apply(id);
			if (parent != null && seen.add(parent.profileId)) {
				out.add(new Entry(depth, ancestorName(depth), parent));
				ancestors(parent, lookup, depth + 1, max, out, seen);
			}
		}
	}

	/** Children, then each child's children, indented, up to {@code generations} down. */
	public static List<Entry> descendants(VillagerProfile p, Map<UUID, List<VillagerProfile>> children, int generations) {
		List<Entry> out = new ArrayList<>();
		descendants(p, children, 1, generations, out, new LinkedHashSet<>());
		return out;
	}

	private static void descendants(VillagerProfile p, Map<UUID, List<VillagerProfile>> children, int depth, int max, List<Entry> out, Set<UUID> seen) {
		if (depth > max) {
			return;
		}
		for (VillagerProfile c : children.getOrDefault(p.profileId, List.of())) {
			if (seen.add(c.profileId)) {
				out.add(new Entry(depth, descendantName(depth), c));
				descendants(c, children, depth + 1, max, out, seen);
			}
		}
	}

	/** Brothers and sisters: full siblings share both parents, half-siblings one. */
	public static List<Entry> siblings(VillagerProfile p, Map<UUID, List<VillagerProfile>> children) {
		Map<UUID, Entry> out = new LinkedHashMap<>();
		for (UUID parent : p.parents) {
			for (VillagerProfile s : children.getOrDefault(parent, List.of())) {
				if (s != p && !out.containsKey(s.profileId)) {
					boolean full = s.parents.size() == p.parents.size() && s.parents.containsAll(p.parents);
					out.put(s.profileId, new Entry(1, full ? "Sibling" : "Half-sibling", s));
				}
			}
		}
		return new ArrayList<>(out.values());
	}

	@Nullable
	public static VillagerProfile partner(VillagerProfile p, Function<UUID, VillagerProfile> lookup) {
		for (Map.Entry<UUID, Relationship> e : p.relationships.all().entrySet()) {
			if (e.getValue().tags.contains(RelationTag.PARTNER)) {
				VillagerProfile other = lookup.apply(e.getKey());
				if (other != null) {
					return other;
				}
			}
		}
		return null;
	}

	/** Family name -> members (living and dead), largest families first. */
	public static Map<String, List<VillagerProfile>> byFamily(Collection<VillagerProfile> people) {
		Map<String, List<VillagerProfile>> out = new HashMap<>();
		for (VillagerProfile p : people) {
			String name = p.familyName == null || p.familyName.isBlank() ? "(no family name)" : p.familyName;
			out.computeIfAbsent(name, k -> new ArrayList<>()).add(p);
		}
		List<Map.Entry<String, List<VillagerProfile>>> sorted = new ArrayList<>(out.entrySet());
		sorted.sort((a, b) -> b.getValue().size() != a.getValue().size() ? b.getValue().size() - a.getValue().size() : a.getKey().compareTo(b.getKey()));
		Map<String, List<VillagerProfile>> result = new LinkedHashMap<>();
		for (var e : sorted) {
			e.getValue().sort(Comparator.comparingDouble(p -> p.birth.asSeasons()));
			result.put(e.getKey(), e.getValue());
		}
		return result;
	}

	/** How many generations a family name goes back among {@code members} (longest parent chain within the family). */
	public static int generations(List<VillagerProfile> members) {
		Map<UUID, VillagerProfile> byId = new HashMap<>();
		for (VillagerProfile m : members) {
			byId.put(m.profileId, m);
		}
		int best = 0;
		for (VillagerProfile m : members) {
			int depth = 1;
			VillagerProfile cur = m;
			Set<UUID> seen = new LinkedHashSet<>();
			while (cur != null && seen.add(cur.profileId)) {
				VillagerProfile next = null;
				for (UUID parent : cur.parents) {
					if (byId.containsKey(parent)) {
						next = byId.get(parent);
						break;
					}
				}
				if (next == null) {
					break;
				}
				depth++;
				cur = next;
			}
			best = Math.max(best, depth);
		}
		return best;
	}

	static String ancestorName(int depth) {
		return switch (depth) {
			case 1 -> "Parent";
			case 2 -> "Grandparent";
			default -> "Great-" + "great-".repeat(depth - 3) + "grandparent";
		};
	}

	static String descendantName(int depth) {
		return switch (depth) {
			case 1 -> "Child";
			case 2 -> "Grandchild";
			default -> "Great-" + "great-".repeat(depth - 3) + "grandchild";
		};
	}
}
