package akru.villagers.village.economy;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The village stores as you'd find them in the storehouse: sacks of wheat and bread, crates of
 * carrots and potatoes, logs and cobble, a few tools. Pure.
 *
 * <p>The economy counts goods in the abstract; the storehouse's barrels and chests show what it
 * counts, one item for each unit, as far as there's room. What a player takes out is taken from the
 * stores, and what they put in is given to them: the next time the stores are counted, the
 * difference between what was put in the barrels ({@code shown}) and what's found there is
 * {@link #delta}.
 */
public final class StoreDisplay {
	/** An item and how many of it, for one slot. */
	public record Stack(String item, int count) {
	}

	private StoreDisplay() {
	}

	/** The items that stand for a good in the stores, most usual first. */
	public static List<String> items(Good g) {
		return switch (g) {
			case GRAIN -> List.of("minecraft:wheat", "minecraft:bread", "minecraft:wheat_seeds");
			case PRODUCE -> List.of("minecraft:carrot", "minecraft:potato", "minecraft:beetroot", "minecraft:apple");
			case MEAT -> List.of("minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken");
			case FISH -> List.of("minecraft:cod", "minecraft:salmon");
			case WOOD -> List.of("minecraft:oak_log", "minecraft:oak_planks");
			case STONE -> List.of("minecraft:cobblestone", "minecraft:stone_bricks");
			case ORE -> List.of("minecraft:coal", "minecraft:iron_ingot");
			case TOOLS -> List.of("minecraft:iron_shovel", "minecraft:iron_hoe", "minecraft:iron_axe", "minecraft:shears");
			case ARMS -> List.of("minecraft:arrow", "minecraft:iron_sword");
			case WOOL -> List.of("minecraft:white_wool", "minecraft:string");
			case LEATHER -> List.of("minecraft:leather");
			case PAPER -> List.of("minecraft:paper", "minecraft:book");
			case HERBS -> List.of("minecraft:fern", "minecraft:brown_mushroom", "minecraft:red_mushroom");
		};
	}

	/** How many of an item go in one slot. */
	public static int stackSize(String item) {
		String p = item.substring(item.indexOf(':') + 1);
		if (p.endsWith("_shovel") || p.endsWith("_hoe") || p.endsWith("_axe") || p.endsWith("_sword") || p.equals("shears")) {
			return 1;
		}
		return 64;
	}

	/**
	 * What to put in {@code slots} slots to show the stores: each good shares the room by how much
	 * of it there is (every good in stock gets at least a slot while there's room), shown by its
	 * items in turn.
	 */
	public static List<Stack> plan(Map<Good, Double> stock, int slots) {
		Map<Good, Integer> units = new EnumMap<>(Good.class);
		Map<Good, Integer> need = new EnumMap<>(Good.class);
		int wanted = 0;
		for (Good g : Good.values()) {
			int u = (int) Math.floor(stock.getOrDefault(g, 0.0) + 1e-9);
			if (u <= 0) {
				continue;
			}
			units.put(g, u);
			int perSlot = stackSize(items(g).get(0));
			int n = (u + perSlot - 1) / perSlot;
			need.put(g, n);
			wanted += n;
		}
		Map<Good, Integer> room = new EnumMap<>(Good.class);
		if (wanted <= slots) {
			room.putAll(need);
		} else {
			int left = slots;
			for (Good g : need.keySet()) {
				if (left > 0) {
					room.put(g, 1);
					left--;
				}
			}
			int extra = wanted - room.size();
			int share = left;
			for (Good g : need.keySet()) {
				if (!room.containsKey(g) || left <= 0) {
					continue;
				}
				int more = Math.min(left, Math.min(need.get(g) - 1, (int) Math.floor((need.get(g) - 1) * (double) share / Math.max(1, extra))));
				room.put(g, room.get(g) + more);
				left -= more;
			}
		}
		List<Stack> out = new ArrayList<>();
		for (Map.Entry<Good, Integer> e : room.entrySet()) {
			Good g = e.getKey();
			List<String> items = items(g);
			int u = units.get(g);
			int n = e.getValue();
			for (int i = 0; i < n && u > 0; i++) {
				String item = items.get(i % items.size());
				int c = Math.min(u, stackSize(item));
				// spread what's left evenly over the slots still to fill, so no one sack is nearly empty
				int slotsLeft = n - i;
				c = Math.min(c, Math.max(1, (u + slotsLeft - 1) / slotsLeft));
				out.add(new Stack(item, c));
				u -= c;
			}
		}
		return out;
	}

	/** How much of each good these stacks hold, by {@link Good#ofItem}. */
	public static Map<Good, Integer> count(List<Stack> stacks) {
		Map<Good, Integer> out = new EnumMap<>(Good.class);
		for (Stack s : stacks) {
			Good g = Good.ofItem(s.item());
			if (g != null && s.count() > 0) {
				out.merge(g, s.count(), Integer::sum);
			}
		}
		return out;
	}

	/** What's been put in (positive) or taken out (negative) since the stores were last set out. */
	public static Map<Good, Integer> delta(Map<Good, Integer> shown, Map<Good, Integer> found) {
		Map<Good, Integer> out = new EnumMap<>(Good.class);
		for (Good g : Good.values()) {
			int d = found.getOrDefault(g, 0) - shown.getOrDefault(g, 0);
			if (d != 0) {
				out.put(g, d);
			}
		}
		return out;
	}
}
