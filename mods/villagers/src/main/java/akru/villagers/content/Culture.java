package akru.villagers.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Identifier;

import akru.villagers.villager.personality.Trait;
import akru.villagers.village.society.SocietyTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A culture template, loaded from {@code data/<namespace>/villagers/cultures/<name>.json}.
 * Covers identity, naming, trait tendencies and how its villages organise themselves ({@link SocietyTemplate}).
 */
public record Culture(
		Identifier id,
		String displayName,
		List<Identifier> villagerTypes,
		List<String> givenNames,
		List<String> familyNames,
		List<String> settlementRoots,
		List<String> settlementSuffixes,
		List<String> waterSuffixes,
		List<String> hillSuffixes,
		List<String> forestSuffixes,
		Map<Trait, Double> traitBias,
		SocietyTemplate society) {

	public static Culture fromJson(Identifier id, JsonObject json) {
		JsonObject names = json.has("names") ? json.getAsJsonObject("names") : new JsonObject();
		JsonObject settlement = json.has("settlement") ? json.getAsJsonObject("settlement") : new JsonObject();
		List<Identifier> types = new ArrayList<>();
		for (String s : strings(json, "villager_types")) {
			Identifier t = Identifier.tryParse(s);
			if (t != null) {
				types.add(t);
			}
		}
		return new Culture(
				id,
				json.has("display_name") ? json.get("display_name").getAsString() : id.getPath(),
				List.copyOf(types),
				strings(names, "given"),
				strings(names, "family"),
				strings(settlement, "roots"),
				strings(settlement, "suffixes"),
				strings(settlement, "water_suffixes"),
				strings(settlement, "hill_suffixes"),
				strings(settlement, "forest_suffixes"),
				traitBias(json),
				SocietyTemplate.fromCulture(json));
	}

	/** Optional "trait_bias": {"brave": 1.5, ...}: multiplies how often a trait appears. Unknown traits are ignored. */
	private static Map<Trait, Double> traitBias(JsonObject json) {
		Map<Trait, Double> bias = new EnumMap<>(Trait.class);
		if (json.has("trait_bias") && json.get("trait_bias").isJsonObject()) {
			for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("trait_bias").entrySet()) {
				Trait t = Trait.byId(e.getKey());
				if (t != null) {
					bias.put(t, Math.max(0.0, e.getValue().getAsDouble()));
				}
			}
		}
		return Map.copyOf(bias);
	}

	private static List<String> strings(JsonObject obj, String key) {
		List<String> out = new ArrayList<>();
		if (obj.has(key) && obj.get(key).isJsonArray()) {
			JsonArray arr = obj.getAsJsonArray(key);
			for (JsonElement e : arr) {
				out.add(e.getAsString());
			}
		}
		return List.copyOf(out);
	}
}
