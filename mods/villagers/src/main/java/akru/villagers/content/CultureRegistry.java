package akru.villagers.content;

import akru.villagers.Villagers;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

import java.io.Reader;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads cultures from datapacks. Datapacks can add cultures or override ours by using the same id. */
public final class CultureRegistry {
	public static final String FOLDER = "villagers/cultures";
	public static final Identifier FALLBACK = new Identifier(Villagers.MOD_ID, "plains");

	private static final Map<Identifier, Culture> CULTURES = new LinkedHashMap<>();
	private static final Map<Identifier, Culture> BY_VILLAGER_TYPE = new LinkedHashMap<>();

	private CultureRegistry() {
	}

	public static void init() {
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public Identifier getFabricId() {
				return new Identifier(Villagers.MOD_ID, "cultures");
			}

			@Override
			public void reload(ResourceManager manager) {
				load(manager);
			}
		});
	}

	private static void load(ResourceManager manager) {
		CULTURES.clear();
		BY_VILLAGER_TYPE.clear();
		for (Map.Entry<Identifier, Resource> entry : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			Identifier file = entry.getKey();
			String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
			Identifier id = new Identifier(file.getNamespace(), path);
			try (Reader reader = entry.getValue().getReader()) {
				JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
				Culture culture = Culture.fromJson(id, json);
				CULTURES.put(id, culture);
				for (Identifier type : culture.villagerTypes()) {
					BY_VILLAGER_TYPE.put(type, culture);
				}
			} catch (Exception e) {
				Villagers.LOGGER.error("Skipping invalid culture file {}", file, e);
			}
		}
		Villagers.LOGGER.info("Loaded {} villager cultures", CULTURES.size());
	}

	public static Culture get(Identifier id) {
		Culture c = id == null ? null : CULTURES.get(id);
		return c != null ? c : fallback();
	}

	/** Culture for a villager type (vanilla or modded). Unknown types use the fallback culture. */
	public static Culture forVillagerType(Identifier villagerType) {
		Culture c = BY_VILLAGER_TYPE.get(villagerType);
		return c != null ? c : fallback();
	}

	public static Collection<Culture> all() {
		return CULTURES.values();
	}

	private static Culture fallback() {
		Culture c = CULTURES.get(FALLBACK);
		if (c != null) {
			return c;
		}
		if (!CULTURES.isEmpty()) {
			return CULTURES.values().iterator().next();
		}
		// no data loaded at all (broken datapack setup): never crash, use a minimal culture
		return new Culture(FALLBACK, "Villagers", List.of(), List.of("Ash", "Bryn", "Cole", "Dara"), List.of("Smith", "Wood"),
				List.of("New"), List.of("ton"), List.of(), List.of(), List.of(), Map.of(),
				akru.villagers.village.society.SocietyTemplate.DEFAULT);
	}
}
