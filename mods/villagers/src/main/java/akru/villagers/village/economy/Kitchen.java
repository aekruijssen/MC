package akru.villagers.village.economy;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The tavern's kitchen: what the cook can make from what's in the pantry, and what's served of an
 * evening. Pure.
 *
 * <p>Ingredients are real and have to be fetched (beetroot from the stores for soup, wheat for
 * bread, mushrooms for stew, meat and fish for the smoker; honey and milk from the farms). The
 * things a cook simply has to hand are not counted, for the sake of play rather than strict
 * crafting: bowls, bottles, buckets and fuel for the smoker are always there.
 */
public final class Kitchen {
	/**
	 * @param result      what it makes, by item id
	 * @param makes       how many
	 * @param ingredients what it takes from the pantry
	 * @param smoker      cooked in the smoker (otherwise made at the bar)
	 */
	public record Recipe(String result, int makes, Map<String, Integer> ingredients, boolean smoker) {
	}

	public static final List<Recipe> RECIPES = List.of(
			new Recipe("minecraft:beetroot_soup", 1, Map.of("minecraft:beetroot", 6), false),
			new Recipe("minecraft:mushroom_stew", 1, Map.of("minecraft:brown_mushroom", 1, "minecraft:red_mushroom", 1), false),
			new Recipe("minecraft:bread", 1, Map.of("minecraft:wheat", 3), false),
			new Recipe("minecraft:cookie", 8, Map.of("minecraft:wheat", 2, "minecraft:cocoa_beans", 1), false),
			new Recipe("minecraft:pumpkin_pie", 1, Map.of("minecraft:pumpkin", 1, "minecraft:sugar", 1, "minecraft:egg", 1), false),
			new Recipe("minecraft:baked_potato", 1, Map.of("minecraft:potato", 1), true),
			new Recipe("minecraft:cooked_beef", 1, Map.of("minecraft:beef", 1), true),
			new Recipe("minecraft:cooked_porkchop", 1, Map.of("minecraft:porkchop", 1), true),
			new Recipe("minecraft:cooked_mutton", 1, Map.of("minecraft:mutton", 1), true),
			new Recipe("minecraft:cooked_chicken", 1, Map.of("minecraft:chicken", 1), true),
			new Recipe("minecraft:cooked_cod", 1, Map.of("minecraft:cod", 1), true),
			new Recipe("minecraft:cooked_salmon", 1, Map.of("minecraft:salmon", 1), true));

	/** Served as they are: drinks, and food that needs no cooking. */
	public static final List<String> READY = List.of("minecraft:honey_bottle", "minecraft:milk_bucket", "minecraft:apple", "minecraft:sweet_berries",
			"minecraft:carrot", "minecraft:melon_slice");

	/** The things a cook keeps to hand without counting (fetched by no one, used up by no one). */
	public static final List<String> TO_HAND = List.of("minecraft:bowl", "minecraft:glass_bottle", "minecraft:bucket", "minecraft:charcoal");

	private Kitchen() {
	}

	/** True if everything the recipe takes is in the pantry. */
	public static boolean can(Recipe r, Map<String, Integer> pantry) {
		for (Map.Entry<String, Integer> e : r.ingredients().entrySet()) {
			if (pantry.getOrDefault(e.getKey(), 0) < e.getValue()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Cooks up to {@code batches} dishes from the pantry, taking turns between recipes so the menu
	 * varies, and returns what was made. The pantry loses the ingredients and gains the dishes.
	 */
	public static Map<String, Integer> cook(Map<String, Integer> pantry, int batches) {
		Map<String, Integer> made = new LinkedHashMap<>();
		for (int b = 0; b < batches; ) {
			boolean any = false;
			for (Recipe r : RECIPES) {
				if (b >= batches) {
					break;
				}
				if (!can(r, pantry)) {
					continue;
				}
				r.ingredients().forEach((k, n) -> pantry.merge(k, -n, Integer::sum));
				pantry.merge(r.result(), r.makes(), Integer::sum);
				made.merge(r.result(), r.makes(), Integer::sum);
				b++;
				any = true;
			}
			if (!any) {
				break;
			}
		}
		pantry.values().removeIf(n -> n <= 0);
		return made;
	}

	/** Something to eat or drink from the pantry (cooked dishes first), taken from it; null if there's nothing. */
	@Nullable
	public static String serve(Map<String, Integer> pantry, Random r) {
		List<String> dishes = new ArrayList<>();
		for (Recipe rec : RECIPES) {
			if (pantry.getOrDefault(rec.result(), 0) > 0) {
				dishes.add(rec.result());
			}
		}
		if (dishes.isEmpty()) {
			for (String s : READY) {
				if (pantry.getOrDefault(s, 0) > 0) {
					dishes.add(s);
				}
			}
		}
		if (dishes.isEmpty()) {
			return null;
		}
		String d = dishes.get(r.nextInt(dishes.size()));
		pantry.merge(d, -1, Integer::sum);
		pantry.values().removeIf(n -> n <= 0);
		return d;
	}

	/** How many dishes are ready to serve. */
	public static int ready(Map<String, Integer> pantry) {
		int n = 0;
		for (Recipe rec : RECIPES) {
			n += pantry.getOrDefault(rec.result(), 0);
		}
		for (String s : READY) {
			n += pantry.getOrDefault(s, 0);
		}
		return n;
	}

	/**
	 * What the cook fetches from the village stores for the kitchen, by item and how many: enough
	 * for a few of each dish the stores can spare, but nothing while the pantry's already full.
	 *
	 * @param stock the village stores, by good
	 */
	public static Map<String, Integer> shopping(Map<Good, Double> stock, Map<String, Integer> pantry) {
		Map<String, Integer> out = new LinkedHashMap<>();
		if (ready(pantry) >= 12) {
			return out;
		}
		// only what the village can spare: a few days' worth must stay in the stores
		if (stock.getOrDefault(Good.PRODUCE, 0.0) >= 20 && pantry.getOrDefault("minecraft:beetroot", 0) < 6) {
			out.put("minecraft:beetroot", 12);
		}
		if (stock.getOrDefault(Good.PRODUCE, 0.0) >= 12 && pantry.getOrDefault("minecraft:potato", 0) < 3) {
			out.put("minecraft:potato", 6);
		}
		if (stock.getOrDefault(Good.GRAIN, 0.0) >= 15 && pantry.getOrDefault("minecraft:wheat", 0) < 3) {
			out.put("minecraft:wheat", 9);
		}
		if (stock.getOrDefault(Good.MEAT, 0.0) >= 8 && pantry.getOrDefault("minecraft:beef", 0) < 2) {
			out.put("minecraft:beef", 4);
		}
		if (stock.getOrDefault(Good.FISH, 0.0) >= 8 && pantry.getOrDefault("minecraft:cod", 0) < 2) {
			out.put("minecraft:cod", 4);
		}
		if (stock.getOrDefault(Good.HERBS, 0.0) >= 6 && pantry.getOrDefault("minecraft:brown_mushroom", 0) < 1) {
			out.put("minecraft:brown_mushroom", 2);
			out.put("minecraft:red_mushroom", 2);
		}
		return out;
	}
}
