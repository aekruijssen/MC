package akru.villagers.village;

import akru.villagers.village.society.CultureValue;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A village's arms: a field colour, a division and a charge, drawn from its culture's colours and
 * what it values most. Stored as plain names (dye colours and vanilla banner pattern ids) so it can
 * be made into a real banner, shown as text, and tested without a game.
 */
public final class Heraldry {
	/** One banner layer: a vanilla banner pattern id (e.g. "circle") and a dye colour id (e.g. "white"). */
	public record Layer(String pattern, String colour) {
	}

	public String field = "white";
	public List<Layer> layers = new ArrayList<>();
	public String blazon = "";

	/** Culture style -> colours that suit it, strongest first. */
	static final Map<String, List<String>> PALETTES = Map.of(
			"plains", List.of("green", "yellow", "white", "red", "brown"),
			"desert", List.of("orange", "yellow", "red", "white", "brown"),
			"savanna", List.of("orange", "red", "brown", "yellow", "black"),
			"taiga", List.of("brown", "green", "white", "black", "red"),
			"snow", List.of("light_blue", "white", "blue", "gray", "red"),
			"jungle", List.of("lime", "green", "yellow", "orange", "brown"),
			"swamp", List.of("green", "brown", "purple", "black", "lime"),
			"generic", List.of("blue", "white", "red", "yellow", "black"));

	/** Value -> pattern id and how it's named. */
	static final Map<CultureValue, String[]> CHARGES = Map.of(
			CultureValue.PIETY, new String[]{"straight_cross", "a cross"},
			CultureValue.MARTIAL, new String[]{"cross", "a saltire"},
			CultureValue.COMMUNITY, new String[]{"circle", "a roundel"},
			CultureValue.WEALTH, new String[]{"rhombus", "a lozenge"},
			CultureValue.NATURE, new String[]{"flower", "a flower"},
			CultureValue.KNOWLEDGE, new String[]{"globe", "a globe"},
			CultureValue.TRADITION, new String[]{"border", "a bordure"},
			CultureValue.HONOUR, new String[]{"stripe_center", "a pale"},
			CultureValue.FREEDOM, new String[]{"stripe_middle", "a fess"});

	private static final String[][] DIVISIONS = {
			{null, ""},
			{"half_vertical", "per pale"},
			{"half_horizontal", "per fess"},
			{"diagonal_left", "per bend"},
			{"triangle_bottom", "with a point"},
			{"stripe_top", "with a chief"}};

	/**
	 * @param style       culture style key (plains, desert, savanna, taiga, snow, jungle, swamp, other)
	 * @param topValue    what the village values most (its charge), or null
	 * @param waterside   whether the village is on a river or the sea (waves in base)
	 */
	public static Heraldry generate(String style, @Nullable CultureValue topValue, boolean waterside, Random r) {
		List<String> palette = new ArrayList<>(PALETTES.getOrDefault(style, PALETTES.get("generic")));
		Heraldry h = new Heraldry();
		h.field = palette.get(r.nextInt(Math.min(3, palette.size())));
		palette.remove(h.field);
		String[] div = DIVISIONS[r.nextInt(DIVISIONS.length)];
		StringBuilder blazon = new StringBuilder(name(h.field));
		String second = null;
		if (div[0] != null) {
			second = palette.remove(r.nextInt(Math.min(2, palette.size())));
			h.layers.add(new Layer(div[0], second));
			blazon.append(' ').append(div[1]).append(" with ").append(name(second));
		}
		String[] charge = CHARGES.get(topValue != null ? topValue : CultureValue.COMMUNITY);
		String chargeColour = contrast(h.field, second, palette);
		h.layers.add(new Layer(charge[0], chargeColour));
		blazon.append(", ").append(charge[1]).append(' ').append(name(chargeColour));
		if (waterside) {
			String wave = contrast(chargeColour, h.field, List.of("blue", "light_blue", "cyan", "white"));
			h.layers.add(new Layer("triangles_bottom", wave));
			blazon.append(", waves of ").append(name(wave)).append(" in base");
		}
		String s = blazon.toString();
		h.blazon = Character.toUpperCase(s.charAt(0)) + s.substring(1);
		return h;
	}

	/** The first colour that differs from both given colours and isn't too close to them. */
	static String contrast(String a, @Nullable String b, List<String> options) {
		for (String c : options) {
			if (!c.equals(a) && !c.equals(b) && !similar(c, a) && (b == null || !similar(c, b))) {
				return c;
			}
		}
		for (String c : List.of("white", "black", "yellow", "red")) {
			if (!c.equals(a) && !c.equals(b)) {
				return c;
			}
		}
		return "white";
	}

	static boolean similar(String x, String y) {
		return x.equals(y) || (x.contains("blue") && y.contains("blue")) || (x.equals("lime") && y.equals("green")) || (x.equals("green") && y.equals("lime"))
				|| (x.equals("orange") && y.equals("yellow")) || (x.equals("yellow") && y.equals("orange"));
	}

	public static String name(String colour) {
		return colour.replace('_', ' ');
	}

	/** Culture style key from a village's structure id or its culture's villager types. */
	public static String style(@Nullable String structureId, List<String> villagerTypes) {
		String s = structureId == null ? "" : structureId;
		for (String key : List.of("plains", "desert", "savanna", "taiga", "snow", "jungle", "swamp")) {
			if (s.contains(key)) {
				return key;
			}
		}
		for (String t : villagerTypes) {
			for (String key : List.of("plains", "desert", "savanna", "taiga", "snow", "jungle", "swamp")) {
				if (t.contains(key)) {
					return key;
				}
			}
		}
		return "generic";
	}
}
