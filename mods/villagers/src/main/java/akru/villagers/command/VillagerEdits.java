package akru.villagers.command;

import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.skills.Skill;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the ops' villager edit commands do to a villager's record, kept apart from the commands so it
 * can be tested. Each returns the line to tell the op; bad requests throw
 * {@link IllegalArgumentException}.
 */
public final class VillagerEdits {
	private VillagerEdits() {
	}

	public static List<String> show(VillagerProfile p) {
		List<String> out = new ArrayList<>();
		out.add(p.displayName() + ", " + p.profession.replace("minecraft:", "") + ", " + p.status.name().toLowerCase(Locale.ROOT)
				+ (p.villageId >= 0 ? ", of village #" + p.villageId : "") + ".");
		List<String> needs = new ArrayList<>();
		for (Need n : Need.values()) {
			needs.add(n.displayName() + " " + VillageEdits.n(p.needs.get(n)));
		}
		out.add("Needs: " + String.join(", ", needs) + ".");
		List<String> skills = new ArrayList<>();
		for (Skill s : Skill.values()) {
			if (p.skills.get(s) >= 1) {
				skills.add(s.displayName() + " " + VillageEdits.n(p.skills.get(s)));
			}
		}
		out.add("Skills: " + (skills.isEmpty() ? "none yet" : String.join(", ", skills)) + ".");
		if (p.personality != null) {
			List<String> axes = new ArrayList<>();
			for (Axis a : Axis.values()) {
				axes.add(a.name().toLowerCase(Locale.ROOT) + " " + VillageEdits.n(p.personality.get(a) * 100));
			}
			out.add("Personality: " + String.join(", ", axes) + ".");
		}
		return out;
	}

	public static String need(VillagerProfile p, Need n, float value) {
		float before = p.needs.get(n);
		p.needs.set(n, value);
		return p.displayName() + ": " + n.displayName() + " " + VillageEdits.n(before) + " → " + VillageEdits.n(p.needs.get(n)) + ".";
	}

	public static String skill(VillagerProfile p, Skill s, float value) {
		float before = p.skills.get(s);
		p.skills.set(s, value);
		return p.displayName() + ": " + s.displayName() + " " + VillageEdits.n(before) + " → " + VillageEdits.n(p.skills.get(s)) + ".";
	}

	/** @param value -100..100, from the axis's second pole to its first (e.g. cautious to bold) */
	public static String personality(VillagerProfile p, Axis a, float value) {
		if (p.personality == null) {
			throw new IllegalArgumentException(p.displayName() + " has no personality on record yet.");
		}
		float before = p.personality.get(a);
		p.personality.set(a, value / 100f);
		return p.displayName() + ": " + a.name().toLowerCase(Locale.ROOT) + " " + VillageEdits.n(before * 100) + " → "
				+ VillageEdits.n(p.personality.get(a) * 100) + " (" + java.util.Objects.requireNonNullElse(a.describe(p.personality.get(a)), "middling") + ").";
	}

	/** "Given" or "Given Family". */
	public static String name(VillagerProfile p, String name) {
		String[] parts = name.trim().split("\\s+", 2);
		if (parts[0].isEmpty() || name.length() > 40) {
			throw new IllegalArgumentException("A name of 1 to 40 characters, please.");
		}
		String old = p.displayName();
		p.givenName = parts[0];
		if (parts.length > 1) {
			p.familyName = parts[1];
		}
		return old + " is now called " + p.displayName() + ".";
	}
}
