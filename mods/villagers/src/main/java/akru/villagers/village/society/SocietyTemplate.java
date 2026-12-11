package akru.villagers.village.society;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How a culture's villages tend to organise themselves: the optional {@code "society"} section of a
 * culture file. Everything left out comes from {@link #DEFAULT}.
 *
 * <pre>
 * "society": {
 *   "values": { "community": 0.8, "tradition": 0.6 },
 *   "attitudes": { "outsiders": 0.2, "trade": 0.5, "violence": -0.3 },
 *   "governments": { "elder_council": 3, "elected_mayor": 2 },
 *   "leader_titles": { "elected_mayor": "Reeve" },
 *   "customs": { "marriage": "...", "funeral": "...", "foods": ["..."], "sayings": ["..."] },
 *   "faiths": [ { "name": "...", "focus": "harvest", "tenets": ["..."], "clergy_title": "..." } ],
 *   "festivals": [ { "name": "...", "kind": "harvest", "when": "Fa20", "days": 3, "faith": "&lt;faith name&gt;" } ],
 *   "hazards": ["fire", "flood", "harsh_winter"],
 *   "laws": [ { "name": "...", "text": "..." } ],
 *   "tavern_words": ["Kettle", "Plough"]
 * }
 * </pre>
 */
public final class SocietyTemplate {
	static final Gson GSON = new GsonBuilder().registerTypeAdapterFactory(LenientEnums.INSTANCE)
			.setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

	public Map<String, Float> values = new LinkedHashMap<>();
	public Map<String, Float> attitudes = new LinkedHashMap<>();
	public Map<String, Float> governments = new LinkedHashMap<>();
	public Map<String, String> leaderTitles = new LinkedHashMap<>();
	public String councilName;
	public Customs customs;
	public List<Faith> faiths = new ArrayList<>();
	public List<Festival> festivals = new ArrayList<>();
	public List<String> hazards = new ArrayList<>();
	public List<Governance.Law> laws = new ArrayList<>();
	public List<String> tavernWords = new ArrayList<>();

	public static final SocietyTemplate DEFAULT = parse(JsonParser.parseString("""
			{
			  "values": { "community": 0.6, "tradition": 0.5, "piety": 0.5, "honour": 0.5, "wealth": 0.45,
			              "knowledge": 0.45, "martial": 0.35, "freedom": 0.5, "nature": 0.5 },
			  "attitudes": { "outsiders": 0.1, "trade": 0.3, "violence": -0.3 },
			  "governments": { "elder_council": 3, "elected_mayor": 2, "hereditary_chief": 1.5, "guild_oligarchy": 0.7,
			                   "theocracy": 0.7, "strongman": 0.4 },
			  "council_name": "Village Council",
			  "customs": {
			    "marriage": "Partners exchange woven cords before the village bell.",
			    "funeral": "The dead are buried with a token of their trade.",
			    "inheritance": "The house passes to the eldest child who stays.",
			    "coming_of_age": "Teenagers spend a season working beside a master.",
			    "greeting": "A raised open hand.",
			    "dress": "Plain wool in earthy colours.",
			    "foods": ["bread", "baked potatoes", "apples"],
			    "taboos": ["Breaking bread with someone you have wronged, without apologising first."],
			    "sayings": ["A full store is a quiet winter.", "Many hands raise the roof."]
			  },
			  "faiths": [
			    { "name": "The Old Hearth", "focus": "ancestors", "clergy_title": "Hearth-keeper", "symbol": "an ember in a clay bowl",
			      "description": "The ancestors watch over the living from the hearth fire.",
			      "worship": "A fire kept burning at the shrine; names of the dead spoken on holy days.",
			      "tenets": ["Remember the dead by name.", "Keep the hearth burning for the stranger."],
			      "taboos": ["Letting the shrine fire go out."] },
			    { "name": "The Turning Way", "focus": "balance", "clergy_title": "Turner", "symbol": "a wheel of four spokes",
			      "description": "Every season gives and takes; a good life keeps the balance.",
			      "worship": "Quiet gatherings at each change of season.",
			      "tenets": ["Take only what the season can spare.", "Repay every kindness."],
			      "taboos": ["Hoarding food in a lean year."] }
			  ],
			  "festivals": [
			    { "name": "Harvest Home", "kind": "harvest", "when": "Fa20", "days": 2,
			      "description": "The last sheaf is carried in and the whole village eats together.",
			      "customs": ["the last sheaf is plaited into a figure", "a long table in the square"] },
			    { "name": "Longest Night", "kind": "midwinter", "when": "Wi15", "days": 1,
			      "description": "Lanterns are lit and kept burning until dawn.",
			      "customs": ["lanterns in every window", "stories of the founders"], "faith": "The Old Hearth" },
			    { "name": "First Furrow", "kind": "seasonal", "when": "Sp3", "days": 1,
			      "description": "The first field is ploughed and blessed.",
			      "customs": ["seed is thrown over the shoulder"] }
			  ],
			  "hazards": ["fire", "harsh_winter", "famine", "flood", "sickness", "storm"],
			  "laws": [
			    { "name": "The Lantern Law", "text": "No open flames in thatched houses after dark." },
			    { "name": "Common Fields", "text": "The common fields are worked by every household in turn." },
			    { "name": "Guest Right", "text": "A traveller may stay three nights before asking the leader's leave." },
			    { "name": "The Ledger", "text": "Every birth, partnership and death is written in the village ledger." },
			    { "name": "Fair Weights", "text": "Every trader's scales are checked each season." },
			    { "name": "Fallow Year", "text": "Each field lies fallow one year in seven." }
			  ],
			  "tavern_words": ["Kettle", "Plough", "Lantern", "Goose", "Barrel", "Anvil", "Wheatsheaf", "Crow"]
			}
			""").getAsJsonObject());

	/** The culture's template, with anything it leaves out filled from the default. */
	public static SocietyTemplate fromCulture(JsonObject cultureJson) {
		JsonElement e = cultureJson.get("society");
		if (e == null || !e.isJsonObject()) {
			return DEFAULT;
		}
		return parse(e.getAsJsonObject()).withDefaults(DEFAULT);
	}

	public static SocietyTemplate parse(JsonObject json) {
		SocietyTemplate t = GSON.fromJson(json, SocietyTemplate.class);
		if (t.values == null) t.values = new LinkedHashMap<>();
		if (t.attitudes == null) t.attitudes = new LinkedHashMap<>();
		if (t.governments == null) t.governments = new LinkedHashMap<>();
		if (t.leaderTitles == null) t.leaderTitles = new LinkedHashMap<>();
		if (t.faiths == null) t.faiths = new ArrayList<>();
		if (t.festivals == null) t.festivals = new ArrayList<>();
		if (t.hazards == null) t.hazards = new ArrayList<>();
		if (t.laws == null) t.laws = new ArrayList<>();
		if (t.tavernWords == null) t.tavernWords = new ArrayList<>();
		t.faiths.removeIf(f -> f == null || f.name == null);
		t.festivals.removeIf(f -> f == null || f.name == null || !f.valid());
		t.laws.removeIf(l -> l == null || l.name == null || l.text == null);
		for (Faith f : t.faiths) {
			if (f.focus == null) f.focus = Faith.Focus.ANCESTORS;
			if (f.tenets == null) f.tenets = new ArrayList<>();
			if (f.taboos == null) f.taboos = new ArrayList<>();
			if (f.clergyTitle == null) f.clergyTitle = "Keeper";
		}
		for (Festival f : t.festivals) {
			if (f.kind == null) f.kind = Festival.Kind.SEASONAL;
			if (f.customs == null) f.customs = new ArrayList<>();
		}
		return t;
	}

	SocietyTemplate withDefaults(SocietyTemplate d) {
		for (var e : d.values.entrySet()) values.putIfAbsent(e.getKey(), e.getValue());
		for (var e : d.attitudes.entrySet()) attitudes.putIfAbsent(e.getKey(), e.getValue());
		if (governments.isEmpty()) governments.putAll(d.governments);
		if (councilName == null) councilName = d.councilName;
		if (customs == null) {
			customs = d.customs;
		} else {
			Customs c = customs;
			if (c.marriage == null) c.marriage = d.customs.marriage;
			if (c.funeral == null) c.funeral = d.customs.funeral;
			if (c.inheritance == null) c.inheritance = d.customs.inheritance;
			if (c.comingOfAge == null) c.comingOfAge = d.customs.comingOfAge;
			if (c.greeting == null) c.greeting = d.customs.greeting;
			if (c.dress == null) c.dress = d.customs.dress;
			if (c.foods == null || c.foods.isEmpty()) c.foods = d.customs.foods;
			if (c.taboos == null || c.taboos.isEmpty()) c.taboos = d.customs.taboos;
			if (c.sayings == null || c.sayings.isEmpty()) c.sayings = d.customs.sayings;
		}
		if (faiths.isEmpty()) faiths = d.faiths;
		if (festivals.isEmpty()) festivals = d.festivals;
		if (hazards.isEmpty()) hazards = d.hazards;
		if (laws.isEmpty()) laws = d.laws;
		if (tavernWords.isEmpty()) tavernWords = d.tavernWords;
		return this;
	}

	public float value(CultureValue v) {
		Float f = values.get(v.id());
		return f == null ? 0.5f : f;
	}

	public float attitude(String key) {
		Float f = attitudes.get(key);
		return f == null ? 0f : f;
	}

	public float governmentWeight(GovernmentType type) {
		Float f = governments.get(type.id());
		return f == null ? 0f : Math.max(0f, f);
	}

	public String leaderTitle(GovernmentType type) {
		String t = leaderTitles.get(type.id());
		return t != null && !t.isBlank() ? t : type.defaultTitle();
	}
}
