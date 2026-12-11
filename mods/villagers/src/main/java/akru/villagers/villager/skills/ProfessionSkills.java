package akru.villagers.villager.skills;

import akru.villagers.Villagers;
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
import java.util.HashMap;
import java.util.Map;

/**
 * Which skill each profession uses, from {@code data/<ns>/villagers/professions/*.json}
 * ({"minecraft:farmer": "farming", ...}). Other mods' professions can be added by data pack;
 * unknown professions default to {@link Skill#CRAFTING}.
 */
public final class ProfessionSkills {
	public static final String FOLDER = "villagers/professions";
	private static final Map<String, Skill> MAP = new HashMap<>();

	private ProfessionSkills() {
	}

	public static void init() {
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public Identifier getFabricId() {
				return new Identifier(Villagers.MOD_ID, "professions");
			}

			@Override
			public void reload(ResourceManager manager) {
				MAP.clear();
				for (Map.Entry<Identifier, Resource> e : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
					try (Reader reader = e.getValue().getReader()) {
						MAP.putAll(parse(JsonParser.parseReader(reader).getAsJsonObject()));
					} catch (Exception ex) {
						Villagers.LOGGER.error("Skipping invalid profession file {}", e.getKey(), ex);
					}
				}
			}
		});
	}

	public static Map<String, Skill> parse(JsonObject json) {
		Map<String, Skill> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : json.entrySet()) {
			Skill s = Skill.byId(e.getValue().getAsString());
			if (s != null) {
				out.put(e.getKey(), s);
			}
		}
		return out;
	}

	/** Primary skill for a profession id, or null for no job (none, nitwit). */
	@Nullable
	public static Skill forProfession(String professionId) {
		if (!isEmployed(professionId)) {
			return null;
		}
		return MAP.getOrDefault(professionId, Skill.CRAFTING);
	}

	public static boolean isEmployed(String professionId) {
		return !professionId.equals("minecraft:none") && !professionId.equals("minecraft:nitwit") && !professionId.isBlank();
	}

	/** Professions with a known skill (for generating histories). */
	public static Map<String, Skill> all() {
		return Map.copyOf(MAP);
	}

	/** For tests. */
	static void putAll(Map<String, Skill> m) {
		MAP.putAll(m);
	}
}
