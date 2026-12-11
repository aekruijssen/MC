package akru.villagers.village.society;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A village's own take on its culture: what it values, how it treats others, and its customs. */
public final class Customs {
	/** {@link CultureValue#id()} -> 0..1. */
	public Map<String, Float> values = new LinkedHashMap<>();
	/** -1 (hostile/closed) .. 1 (welcoming/open). */
	public float outsiders;
	public float trade;
	/** -1 (abhors violence) .. 1 (quick to fight). */
	public float violence;
	public String marriage;
	public String funeral;
	public String inheritance;
	public String comingOfAge;
	public String greeting;
	public String dress;
	public List<String> foods = new ArrayList<>();
	public List<String> taboos = new ArrayList<>();
	public List<String> sayings = new ArrayList<>();

	public float value(CultureValue v) {
		Float f = values.get(v.id());
		return f == null ? 0.5f : f;
	}

	public void setValue(CultureValue v, float weight) {
		values.put(v.id(), Math.max(0f, Math.min(1f, weight)));
	}

	/** Values from most to least important. */
	public List<CultureValue> ranked() {
		List<CultureValue> out = new ArrayList<>(List.of(CultureValue.values()));
		out.sort((a, b) -> Float.compare(value(b), value(a)));
		return out;
	}

	public static String attitude(float v, String low, String mid, String high) {
		return v < -0.33f ? low : v > 0.33f ? high : mid;
	}
}
