package akru.villagers.net;

import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.Season;
import akru.villagers.village.Village;
import akru.villagers.village.build.Building;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.economy.Ledger;
import akru.villagers.village.environment.EnvironmentProfile;
import akru.villagers.village.environment.Hazard;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.Issue;
import akru.villagers.village.society.Society;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The village's land, stores and market on screen: the Economy and Environment tabs and the notice board. */
public final class EconomyViews {
	private EconomyViews() {
	}

	/** A few lines for the village overview: arms, land, stores, buildings. */
	static void overview(ViewModel vm, Village v) {
		if (v.heraldry != null) {
			vm.kv("Arms", v.heraldry.blazon);
		}
		if (v.environment != null && v.environment.samples > 0) {
			vm.kv("Land", v.environment.describe());
		}
		if (!v.disasters.isEmpty()) {
			List<String> troubles = new ArrayList<>();
			for (akru.villagers.village.disaster.Disaster d : v.disasters) {
				troubles.add(d.kind.displayName() + (d.severity >= 0.75f ? " (terrible)" : d.severity >= 0.5f ? " (bad)" : "") + " since " + d.started
						+ ", lasting " + d.days + " days");
			}
			vm.kv("Troubles", String.join("; ", troubles));
		}
		Economy e = v.economy;
		if (e != null) {
			vm.kv("Stores", days(e.foodDays()) + " of food, " + Math.round(e.treasury) + " emeralds in the treasury");
		}
		if (v.project != null) {
			vm.kv("Building", project(v));
		}
		if (!v.buildings.isEmpty()) {
			List<String> names = new ArrayList<>();
			for (Building b : v.buildings) {
				names.add((b.name != null ? b.name + ", " + b.kind.displayName().toLowerCase() : b.kind.displayName().toLowerCase()) + " (" + b.x + " " + b.y + " " + b.z + ")");
			}
			vm.kv("Civic buildings", String.join(", ", names));
		}
	}

	static void economyTab(ViewModel vm, Village v) {
		vm.tab("Economy");
		Economy e = v.economy;
		if (e == null) {
			vm.text("No stores kept yet: the village's economy starts once it has people (and village economies are enabled in the config).");
			return;
		}
		vm.header("Stores");
		vm.kv("Treasury", Math.round(e.treasury) + " emeralds");
		vm.kv("Food", days(e.foodDays()) + " at today's needs");
		for (Good g : Good.values()) {
			double stock = e.stock(g);
			double demand = e.demand.getOrDefault(g, 0.0);
			if (stock < 0.05 && demand < 0.005) {
				continue;
			}
			vm.kv(g.displayName(), Math.round(stock) + "  ·  " + (demand > 0.005 ? days(e.daysOf(g)) : "no need") + "  ·  " + price(e.price(g))
					+ (e.met(g) < 0.5 ? "  ·  SHORT" : ""));
		}
		ledger(vm, "This season so far", e.season);
		if (e.lastSeason != null) {
			ledger(vm, "Last season", e.lastSeason);
		}
		Society s = v.society;
		if (s != null) {
			vm.header("Policies that shape the economy");
			Governance g = s.governance;
			vm.kv(Governance.Policy.TAXES.displayName(), Math.round(g.policy(Governance.Policy.TAXES)) + "  (how much is kept back in store)");
			vm.kv(Governance.Policy.TRADE.displayName(), Math.round(g.policy(Governance.Policy.TRADE)) + "  (how much is bought and sold with outsiders)");
			vm.kv(Governance.Policy.FESTIVALS.displayName(), Math.round(g.policy(Governance.Policy.FESTIVALS)) + "  (food set aside for feast days)");
			vm.kv(Governance.Policy.DEFENCE.displayName(), Math.round(g.policy(Governance.Policy.DEFENCE)) + "  (arms for the militia)");
		}
		vm.text("Each day villagers' work fills the stores (by trade, skill, mood, the land and the season), the stores feed, warm and clothe "
				+ "the village, food spoils, surplus is sold to passing traders and shortages bought. Prices follow supply: scarce goods cost more "
				+ "in trades, plentiful ones less.");
	}

	private static void ledger(ViewModel vm, String title, Ledger l) {
		vm.header(title + " (" + l.days + " day" + (l.days == 1 ? "" : "s") + ")");
		vm.kv("Made", list(l.produced));
		vm.kv("Used", list(l.consumed));
		if (!l.sold.isEmpty()) {
			vm.kv("Sold", list(l.sold));
		}
		if (!l.bought.isEmpty()) {
			vm.kv("Bought", list(l.bought));
		}
		if (!l.spoiled.isEmpty()) {
			vm.kv("Spoiled", list(l.spoiled));
		}
		vm.kv("Money", "+" + Math.round(l.income) + " / -" + Math.round(l.spent) + " emeralds");
	}

	static String list(Map<Good, Double> m) {
		List<String> parts = new ArrayList<>();
		m.entrySet().stream().sorted(Map.Entry.<Good, Double>comparingByValue().reversed())
				.filter(en -> en.getValue() >= 0.5)
				.forEach(en -> parts.add(Math.round(en.getValue()) + " " + en.getKey().displayName().toLowerCase()));
		return parts.isEmpty() ? "nothing to speak of" : String.join(", ", parts);
	}

	static void environmentTab(ViewModel vm, Village v, CalendarInstant now) {
		vm.tab("Environment");
		EnvironmentProfile e = v.environment;
		if (e == null || e.samples == 0) {
			vm.text("Not surveyed yet: the land is surveyed when the area around the village centre is loaded.");
			return;
		}
		vm.header("Climate");
		vm.kv("Climate", e.climate.displayName() + " — " + e.climate.description());
		vm.kv("Temperature", String.format("%.2f", e.temperature));
		vm.kv("Rainfall", String.format("%.2f", e.rainfall));
		vm.kv("Water", e.water.displayName());
		vm.kv("Elevation", "y " + e.elevation + (e.ruggedness > 0.5f ? ", hilly" : ""));
		Season season = now.season();
		vm.kv("This season", season.displayName() + ": crops grow at " + Math.round(e.climate.growth(season) * 100) + "%"
				+ (e.climate.cold(season) > 0 ? ", homes need fuel (" + Math.round(e.climate.cold(season) * 100) + "% cold)" : ""));
		vm.header("Resources");
		vm.kv("Woods", Views.bar(e.forest * 100));
		vm.kv("Soil", Views.bar(e.fertility * 100));
		vm.kv("Pasture", Views.bar(e.pasture * 100));
		vm.kv("Fish", Views.bar(e.fish * 100));
		vm.kv("Stone", Views.bar(e.stone * 100));
		vm.kv("Ore", Views.bar(e.ore * 100));
		if (!e.ores.isEmpty()) {
			List<String> ores = new ArrayList<>();
			e.ores.forEach((k, n) -> ores.add(k + " (" + n + "‰)"));
			vm.kv("Ores near the surface", String.join(", ", ores));
		}
		vm.kv("Crops that grow here", e.crops.isEmpty() ? "none to speak of" : String.join(", ", e.crops));
		if (!e.animals.isEmpty()) {
			List<String> a = new ArrayList<>();
			e.animals.keySet().stream().limit(10).forEach(k -> a.add(Views.prettyId(k)));
			vm.kv("Animals", String.join(", ", a));
		}
		vm.header("Biomes");
		e.biomes.entrySet().stream().limit(6).forEach(b -> vm.kv(Views.prettyId(b.getKey()), Math.round(b.getValue() * 100) + "%"));
		vm.header("Hazards");
		for (Hazard h : e.hazards) {
			vm.kv(h.displayName(), h.description());
		}
	}

	/** What the notice board says: news, holidays, elections, laws, what the village wants and has to spare. */
	public static ViewModel noticeBoard(MinecraftServer server, Village v) {
		WorldData data = WorldData.get(server);
		CalendarInstant now = data.calendar.now();
		ViewModel vm = new ViewModel(v.name + " Notice Board", Views.date(now) + "  (" + Views.dateLong(now) + ")");
		Society s = v.society;

		vm.tab("Notices");
		if (v.heraldry != null) {
			vm.kv("Arms of " + v.name, v.heraldry.blazon);
		}
		if (s != null) {
			Governance g = s.governance;
			if (g.leader != null) {
				vm.kv(g.title(), g.leader.name);
			}
			if (g.nextElection != null) {
				vm.kv("Next election", g.nextElection);
			}
			Festival next = null;
			int best = Integer.MAX_VALUE;
			for (Festival f : s.festivals) {
				if (!f.valid()) {
					continue;
				}
				int d = f.daysUntil(now);
				if (d < best) {
					best = d;
					next = f;
				}
			}
			if (next != null) {
				vm.kv(best == 0 ? "Today" : "Coming up", next.name + (best == 0 ? "" : " in " + best + " day" + (best == 1 ? "" : "s")) + " (" + next.when + ")");
			}
			if (v.project != null) {
				vm.kv("Building", project(v));
			}
			if (!s.issues.isEmpty()) {
				vm.header("The village is talking about");
				for (Issue i : s.issues) {
					vm.text("• " + i.title);
				}
			}
		}
		vm.header("News");
		List<String> news = new ArrayList<>(v.chronicle);
		int from = Math.max(0, news.size() - 12);
		List<String> recent = new ArrayList<>(news.subList(from, news.size()));
		java.util.Collections.reverse(recent);
		if (recent.isEmpty()) {
			vm.text("Nothing posted yet.");
		}
		for (String line : recent) {
			vm.text(line);
		}

		vm.tab("Market");
		Economy e = v.economy;
		if (e == null) {
			vm.text("No market notices: the village keeps no stores yet.");
		} else {
			List<Good> wanted = new ArrayList<>();
			List<Good> spare = new ArrayList<>();
			for (Good g : Good.values()) {
				if (e.demand.getOrDefault(g, 0.0) <= 0.005 && e.stock(g) < 0.5) {
					continue;
				}
				if (e.price(g) >= 1.3) {
					wanted.add(g);
				} else if (e.price(g) <= 0.75 && e.stock(g) >= 1) {
					spare.add(g);
				}
			}
			wanted.sort(Comparator.comparingDouble((Good g) -> -e.price(g)));
			spare.sort(Comparator.comparingDouble(e::price));
			vm.header("Wanted — the village pays well for");
			if (wanted.isEmpty()) {
				vm.text("Nothing in particular: the stores are well stocked.");
			}
			for (Good g : wanted) {
				vm.kv(g.displayName(), price(e.price(g)) + "  ·  " + days(e.daysOf(g)) + " left");
			}
			vm.header("Plenty — going cheap");
			if (spare.isEmpty()) {
				vm.text("Nothing to spare at the moment.");
			}
			for (Good g : spare) {
				vm.kv(g.displayName(), price(e.price(g)) + "  ·  " + Math.round(e.stock(g)) + " in store");
			}
			vm.text("Villagers' trade prices follow these: they charge more for what's scarce and pay more for what the village needs.");
		}

		akru.villagers.player.PlayerViews.requestsTab(vm, v, data);

		vm.tab("Laws");
		List<Governance.Law> laws = s == null ? List.of() : s.governance.laws.stream().filter(l -> l.repealed == null).toList();
		if (laws.isEmpty()) {
			vm.text("No laws posted.");
		}
		for (Governance.Law law : laws) {
			akru.villagers.village.society.Laws.Effect effect = akru.villagers.village.society.Laws.effect(law.name);
			vm.kv(law.name, law.text + (effect != null ? " [" + effect.does() + "]" : "") + (law.enacted != null ? "  (since " + law.enacted + ")" : ""));
		}
		if (akru.villagers.village.justice.JusticeLife.on()) {
			vm.header("Justice");
			vm.kv("Kept by", (s == null ? "the elders" : s.governance.type.displayName().toLowerCase()) + ", watchfulness "
					+ Math.round(akru.villagers.village.justice.JusticeLife.watch(v, v.members.size()) * 100) + "%");
			java.util.List<String> cases = v.justice.cases;
			if (cases.isEmpty()) {
				vm.text("No cases lately.");
			}
			for (int i = cases.size() - 1; i >= Math.max(0, cases.size() - 10); i--) {
				vm.text(cases.get(i));
			}
		}

		economyTab(vm, v);
		return vm;
	}

	static String project(Village v) {
		var p = v.project;
		String state = !p.supplied() ? "gathering materials" : "at work";
		return "a " + p.kind.displayName().toLowerCase() + " " + p.why + " (since " + p.started + "; " + Math.round(p.progress() * 100) + "%, " + state + ")";
	}

	static String days(double d) {
		if (d >= 99) {
			return "plenty";
		}
		long n = Math.round(d);
		return n + " day" + (n == 1 ? "" : "s");
	}

	static String price(double index) {
		if (index >= 2) {
			return "very dear (x" + String.format("%.1f", index) + ")";
		}
		if (index >= 1.3) {
			return "dear (x" + String.format("%.1f", index) + ")";
		}
		if (index <= 0.6) {
			return "very cheap (x" + String.format("%.1f", index) + ")";
		}
		if (index <= 0.8) {
			return "cheap (x" + String.format("%.1f", index) + ")";
		}
		return "normal";
	}
}
