package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The laws that do something, read from a village's laws in force by name (so the cultures' and data
 * packs' laws work without extra fields): fewer fires, a night watch, blood price, guest right, a
 * forest law, healers and water rights. Every other law is custom only. Pure.
 */
public final class Laws {
	public enum Effect {
		/** Fewer fires. */
		FIRE_CARE("fewer fires break out", "lantern law", "fire right"),
		/** More crime is caught, and less is tried. */
		WATCH("more wrongdoers are caught", "night watch"),
		/** A killing can be paid for, rather than making the killer an outlaw. */
		BLOOD_PRICE("a killing can be paid for", "blood price"),
		/** A stranger's first small offence is forgiven. */
		GUEST_RIGHT("a guest's first small offence is forgiven", "guest right"),
		/** Felling trees near the village is an offence. */
		FOREST("felling trees near the village is an offence", "forest law", "no felling"),
		/** Sickness is gentler. */
		HEALERS("sickness is gentler", "healer's due", "healers' due"),
		/** Droughts are gentler. */
		WATER("droughts are gentler", "water right", "shade law");

		private final String does;
		private final List<String> names;

		Effect(String does, String... names) {
			this.does = does;
			this.names = List.of(names);
		}

		public String does() {
			return does;
		}

		boolean matches(String lawName) {
			String n = lawName.toLowerCase(Locale.ROOT).replace("the ", "").trim();
			return names.stream().anyMatch(n::equals);
		}
	}

	/** How much likelier a fire is under {@link Effect#FIRE_CARE}. */
	public static final double FIRE_CARE = 0.6;
	/** How much gentler sickness or drought is under the healers' and water laws. */
	public static final double EASE = 0.6;

	private final List<Effect> effects;

	private Laws(List<Effect> effects) {
		this.effects = effects;
	}

	public static final Laws NONE = new Laws(List.of());

	public static Laws of(@Nullable Collection<Governance.Law> laws) {
		List<Effect> out = new ArrayList<>();
		if (laws != null) {
			for (Governance.Law l : laws) {
				if (l == null || l.name == null || l.repealed != null) {
					continue;
				}
				Effect e = effect(l.name);
				if (e != null && !out.contains(e)) {
					out.add(e);
				}
			}
		}
		return new Laws(out);
	}

	@Nullable
	public static Effect effect(String lawName) {
		for (Effect e : Effect.values()) {
			if (e.matches(lawName)) {
				return e;
			}
		}
		return null;
	}

	public boolean has(Effect e) {
		return effects.contains(e);
	}

	public List<Effect> effects() {
		return effects;
	}
}
