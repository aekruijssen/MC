package akru.villagers.village;

import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.Tie;
import akru.villagers.villager.needs.Need;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Village stats derived from the villagers and the village's society (never set directly; see the
 * project plan, section 3.7). Where it matters, the spread is kept as well as the average: an
 * average of "content" can hide a miserable few. Pure logic.
 */
public final class VillageStats {
	private VillageStats() {
	}

	/**
	 * One living villager, as the stats see them. {@code needs} is indexed by {@link Need#ordinal()},
	 * values 0..100. {@code liked}: how many villagers of the same village they like.
	 */
	public record Member(float mood, float[] needs, float homeQuality, float skill, boolean employed, boolean adult, boolean elder,
			int liked, float goalProgress) {
		float need(Need n) {
			return needs[n.ordinal()];
		}
	}

	/** @param violentDeaths villagers of this village killed by monsters or people in the past year */
	public record Inputs(List<Member> members, @Nullable Society society, int violentDeaths, double ageYears, boolean golem,
			@Nullable akru.villagers.village.economy.Economy economy) {
		public Inputs(List<Member> members, @Nullable Society society, int violentDeaths, double ageYears, boolean golem) {
			this(members, society, violentDeaths, ageYears, golem, null);
		}
	}

	/** {@code low}: how many are below 35. */
	public record Spread(float min, float max, int low, int count) {
	}

	public record Stat(String name, float value, String why, @Nullable Spread spread) {
	}

	public static List<Stat> compute(Inputs in) {
		List<Member> m = in.members();
		Society s = in.society();
		List<Stat> out = new ArrayList<>();
		int n = m.size();
		if (n == 0) {
			return out;
		}
		long adults = m.stream().filter(Member::adult).count();
		float employment = adults == 0 ? 0 : m.stream().filter(x -> x.adult() && x.employed()).count() / (float) adults;
		long openPlaces = s == null ? 0 : s.establishments.stream().filter(Establishment::open).count();
		boolean watchtower = s != null && s.establishments.stream().anyMatch(e -> e.open() && e.kind == Establishment.Kind.WATCHTOWER);
		Organization militia = s == null ? null : s.organizations.stream().filter(o -> o.active() && o.kind == Organization.Kind.MILITIA).findFirst().orElse(null);
		float legitimacy = s == null ? 50 : s.governance.legitimacy;

		float prosperity;
		String why;
		var eco = in.economy();
		if (eco == null) {
			prosperity = employment * 35 + mean(m, Member::skill) * 0.3f + Math.min(20, openPlaces * 2) + mean(m, x -> x.need(Need.HUNGER)) * 0.15f;
			why = Math.round(employment * 100) + "% of adults at work, " + openPlaces + " establishments";
		} else {
			double foodDays = eco.foodDays();
			long short_ = eco.met.values().stream().filter(x -> x < 0.5).count();
			double wealth = eco.treasury / Math.max(1, n);
			prosperity = (float) (employment * 25 + mean(m, Member::skill) * 0.2f + Math.min(15, openPlaces * 1.5f) + Math.min(20, foodDays * 0.7)
					+ Math.min(15, wealth * 1.5) - short_ * 4);
			why = Math.round(employment * 100) + "% at work, " + Math.round(Math.min(99, foodDays)) + " days of food, "
					+ Math.round(eco.treasury) + " emeralds" + (short_ > 0 ? ", " + short_ + " short" : "");
		}
		out.add(new Stat("Prosperity", clamp(prosperity), why, null));

		out.add(new Stat("Happiness", clamp(mean(m, Member::mood)), "the average mood", spread(m, Member::mood)));

		ToDoubleFunction<Member> comfort = x -> x.need(Need.COMFORT) * 0.5 + x.need(Need.WARMTH) * 0.2 + x.homeQuality() * 0.3;
		out.add(new Stat("Comfort", clamp(mean(m, comfort)), "homes, warmth and food", spread(m, comfort)));

		ToDoubleFunction<Member> fulfilment = x -> x.need(Need.FULFILMENT) * 0.6 + x.need(Need.RESPECT) * 0.3 + x.goalProgress() * 10;
		out.add(new Stat("Fulfilment", clamp(mean(m, fulfilment)), "meaningful work, respect and life goals", spread(m, fulfilment)));

		int guards = militia == null ? 0 : militia.members.size();
		float safety = mean(m, x -> x.need(Need.SECURITY)) * 0.6f + Math.min(20, guards * 4) + (watchtower ? 10 : 0) + (in.golem() ? 10 : 0)
				- in.violentDeaths() * 12;
		out.add(new Stat("Safety", clamp(safety), (guards > 0 ? guards + " in the militia" : "no militia") + (watchtower ? ", a watchtower" : "")
				+ (in.violentDeaths() > 0 ? ", " + in.violentDeaths() + " killed this past year" : ""), null));

		float density = n <= 1 ? 0.5f : (float) mean(m, Member::liked) / (n - 1);
		long feuds = s == null ? 0 : s.ties.stream().filter(t -> t.kind == Tie.Kind.FEUD).count();
		long rivalries = s == null ? 0 : s.ties.stream().filter(t -> t.kind == Tie.Kind.RIVALRY).count();
		float cohesion = 15 + Math.min(1f, density) * 55 + legitimacy * 0.3f - feuds * 8 - rivalries * 4;
		out.add(new Stat("Cohesion", clamp(cohesion), Math.round(Math.min(1f, density) * 100) + "% of neighbours on good terms, legitimacy " + Math.round(legitimacy)
				+ (feuds > 0 ? ", " + feuds + " feud" + (feuds == 1 ? "" : "s") : ""), null));

		if (s != null) {
			Faith main = s.mainFaith();
			float elders = m.stream().filter(Member::elder).count() / (float) n;
			float culture = Math.min(30, s.festivals.size() * 6) + (main != null ? main.devotion * 0.3f : 0) + elders * 20
					+ s.customs.value(CultureValue.TRADITION) * 20;
			out.add(new Stat("Culture strength", clamp(culture), s.festivals.size() + " holidays kept" + (main != null ? ", devotion " + Math.round(main.devotion) : ""), null));
			long groups = s.organizations.stream().filter(Organization::active).count();
			float renown = s.events.size() * 1.5f + groups * 5 + openPlaces * 3 + (float) in.ageYears() * 1.5f;
			out.add(new Stat("Renown", clamp(renown), Math.round(in.ageYears()) + " years of history, " + groups + " groups", null));
		}
		return out;
	}

	static Spread spread(List<Member> m, ToDoubleFunction<Member> f) {
		float min = Float.MAX_VALUE;
		float max = -Float.MAX_VALUE;
		int low = 0;
		for (Member x : m) {
			float v = (float) f.applyAsDouble(x);
			min = Math.min(min, v);
			max = Math.max(max, v);
			if (v < 35) {
				low++;
			}
		}
		return new Spread(clamp(min), clamp(max), low, m.size());
	}

	private static float mean(List<Member> m, ToDoubleFunction<Member> f) {
		double sum = 0;
		for (Member x : m) {
			sum += f.applyAsDouble(x);
		}
		return m.isEmpty() ? 0 : (float) (sum / m.size());
	}

	private static float clamp(double v) {
		return Math.round(Math.max(0, Math.min(100, v)));
	}
}
