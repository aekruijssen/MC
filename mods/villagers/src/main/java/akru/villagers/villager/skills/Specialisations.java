package akru.villagers.villager.skills;

import akru.villagers.Villagers;
import akru.villagers.villager.personality.Trait;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Specialisations a villager can take up on reaching Journeyman, e.g. Farmer → Vintner, Herbalist.
 * Loaded from {@code data/<ns>/villagers/specialisations/*.json}:
 * {"minecraft:farmer": ["Vintner", {"name": "Herbalist", "traits": ["green_thumb"]}]}.
 * Traits listed make that specialisation more likely for villagers who have them.
 */
public final class Specialisations {
	public static final String FOLDER = "villagers/specialisations";
	/** A specialist learns their primary skill this much faster. */
	public static final float LEARNING_BONUS = 1.1f;
	private static final Map<String, List<Option>> MAP = new HashMap<>();

	public record Option(String name, Set<Trait> traits) {
	}

	private Specialisations() {
	}

	public static void init() {
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public Identifier getFabricId() {
				return new Identifier(Villagers.MOD_ID, "specialisations");
			}

			@Override
			public void reload(ResourceManager manager) {
				MAP.clear();
				for (Map.Entry<Identifier, Resource> e : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
					try (Reader reader = e.getValue().getReader()) {
						MAP.putAll(parse(JsonParser.parseReader(reader).getAsJsonObject()));
					} catch (Exception ex) {
						Villagers.LOGGER.error("Skipping invalid specialisation file {}", e.getKey(), ex);
					}
				}
			}
		});
	}

	public static Map<String, List<Option>> parse(JsonObject json) {
		Map<String, List<Option>> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : json.entrySet()) {
			List<Option> options = new ArrayList<>();
			for (JsonElement el : e.getValue().getAsJsonArray()) {
				if (el.isJsonPrimitive()) {
					options.add(new Option(el.getAsString(), Set.of()));
				} else {
					JsonObject o = el.getAsJsonObject();
					EnumSet<Trait> traits = EnumSet.noneOf(Trait.class);
					if (o.has("traits")) {
						for (JsonElement t : o.getAsJsonArray("traits")) {
							Trait trait = Trait.byId(t.getAsString());
							if (trait != null) {
								traits.add(trait);
							}
						}
					}
					options.add(new Option(o.get("name").getAsString(), traits));
				}
			}
			if (!options.isEmpty()) {
				out.put(e.getKey(), options);
			}
		}
		return out;
	}

	public static List<Option> forProfession(String professionId) {
		return MAP.getOrDefault(professionId, List.of());
	}

	/** Pick one, weighted toward specialisations that suit the villager's traits. Null if there are none. */
	@Nullable
	public static String choose(List<Option> options, Set<Trait> traits, Random random) {
		if (options.isEmpty()) {
			return null;
		}
		double[] w = new double[options.size()];
		double total = 0;
		for (int i = 0; i < w.length; i++) {
			long matches = options.get(i).traits().stream().filter(traits::contains).count();
			w[i] = 1.0 + 3.0 * matches;
			total += w[i];
		}
		double r = random.nextDouble() * total;
		for (int i = 0; i < w.length; i++) {
			r -= w[i];
			if (r <= 0) {
				return options.get(i).name();
			}
		}
		return options.get(w.length - 1).name();
	}

	public static Map<String, List<Option>> all() {
		return Map.copyOf(MAP);
	}

	/** For tests. */
	static void putAll(Map<String, List<Option>> m) {
		MAP.putAll(m);
	}
}
