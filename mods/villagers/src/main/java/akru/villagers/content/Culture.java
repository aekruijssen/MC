package akru.villagers.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * A culture template, loaded from {@code data/<namespace>/villagers/cultures/<name>.json}.
 * Phase 0 covers identity and naming; values, customs, governance preferences etc. are added in Phase 2.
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
		List<String> forestSuffixes) {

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
				strings(settlement, "forest_suffixes"));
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
