package akru.villagers.net;

import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.Village;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Customs;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Issue;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.Tie;
import akru.villagers.villager.VillagerProfile;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** The village screen's society tabs, and a villager's place in their village's society. */
final class SocietyViews {
	private SocietyViews() {
	}

	private static final String NONE = "Nothing recorded yet. Use /villagers state generate, or load a state, to give this village a society.";

	/** A few lines for the village overview. */
	static void overview(ViewModel vm, Village v, WorldData data, CalendarInstant now) {
		Society s = v.society;
		if (s == null) {
			return;
		}
		vm.header("Society");
		vm.kv("Government", s.governance.type.displayName());
		ref(vm, s.governance.title(), s.governance.leader, data, "vacant");
		Faith f = s.mainFaith();
		if (f != null) {
			vm.kv("Faith", f.name + (s.faiths.size() > 1 ? " (and " + (s.faiths.size() - 1) + " other)" : ""));
		}
		vm.kv("Holds dear", String.join(", ", s.customs.ranked().subList(0, 3).stream().map(CultureValue::displayName).toList()));
		Festival today = null;
		Festival next = null;
		for (Festival fe : s.festivals) {
			if (fe.isOn(now)) {
				today = fe;
			}
			if (fe.valid() && (next == null || fe.daysUntil(now) < next.daysUntil(now))) {
				next = fe;
			}
		}
		if (today != null) {
			vm.kv("Today", "★ " + today.name + " ★");
		}
		if (next != null && next != today) {
			int days = next.daysUntil(now);
			vm.kv("Next holiday", next.name + (days == 0 ? " (today)" : " in " + days + " day" + (days == 1 ? "" : "s")));
		}
		long groups = s.organizations.stream().filter(Organization::active).count();
		long places = s.establishments.stream().filter(Establishment::open).count();
		vm.kv("Groups and places", groups + " group" + (groups == 1 ? "" : "s") + ", " + places + " establishment" + (places == 1 ? "" : "s"));
	}

	/** Derived village stats, with how evenly they're spread. */
	static void stats(ViewModel vm, net.minecraft.server.MinecraftServer server, Village v, WorldData data, CalendarInstant now, List<VillagerProfile> members) {
		List<akru.villagers.village.VillageStats.Member> in = new ArrayList<>();
		java.util.Set<UUID> ids = new java.util.HashSet<>(v.members);
		for (VillagerProfile p : members) {
			if (!p.hasMind()) {
				continue;
			}
			float[] needs = new float[akru.villagers.villager.needs.Need.values().length];
			for (akru.villagers.villager.needs.Need n : akru.villagers.villager.needs.Need.values()) {
				needs[n.ordinal()] = p.needs.get(n);
			}
			akru.villagers.villager.skills.Skill primary = akru.villagers.villager.skills.ProfessionSkills.forProfession(p.profession);
			var stage = p.lifeStage(now);
			int liked = (int) p.relationships.all().entrySet().stream().filter(e -> ids.contains(e.getKey()) && e.getValue().affinity > 20).count();
			in.add(new akru.villagers.village.VillageStats.Member(p.mood.typicalScore(), needs, p.homeQuality, primary == null ? 0 : p.skills.get(primary),
					primary != null && akru.villagers.villager.GrowthLogic.canWork(stage),
					stage.stage().ordinal() >= akru.villagers.core.calendar.LifeStage.YOUNG_ADULT.ordinal(),
					stage.stage() == akru.villagers.core.calendar.LifeStage.ELDER, liked,
					p.goals.averageProgress(akru.villagers.villager.VillagerSimulation.goalInputs(p, data, primary))));
		}
		int violent = 0;
		if (v.society != null) {
			for (HistoricalEvent e : v.society.events) {
				if (e.kind == HistoricalEvent.Kind.RAID) {
					try {
						double when = CalendarInstant.of(CalendarDate.parse(e.date), akru.villagers.core.VillagersConfig.get().startingYear, now.seasonLength()).asSeasons();
						if (now.asSeasons() - when <= 4) {
							violent += e.deaths;
						}
					} catch (RuntimeException ignored) {
						// unreadable date
					}
				}
			}
		}
		CalendarInstant since = v.founded != null ? v.founded : v.recordedOn;
		double age = since == null ? 0 : (now.asSeasons() - since.asSeasons()) / 4.0;
		boolean golem = false;
		var world = server.getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD, new net.minecraft.util.Identifier(v.dimension)));
		if (world != null) {
			golem = !world.getEntitiesByClass(net.minecraft.entity.passive.IronGolemEntity.class, new net.minecraft.util.math.Box(v.center).expand(48), e -> true).isEmpty();
		}
		var stats = akru.villagers.village.VillageStats.compute(new akru.villagers.village.VillageStats.Inputs(in, v.society, violent, age, golem));
		if (stats.isEmpty()) {
			return;
		}
		vm.header("Village stats");
		for (var st : stats) {
			vm.kv(st.name(), Views.bar(st.value()) + "   " + st.why());
			if (st.spread() != null && st.spread().count() > 1) {
				var sp = st.spread();
				vm.kv("", "from " + Math.round(sp.min()) + " to " + Math.round(sp.max())
						+ (sp.low() > 0 ? "; " + sp.low() + " of " + sp.count() + " villagers are struggling" : "; nobody is left behind"));
			}
		}
	}

	static void tabs(ViewModel vm, Village v, WorldData data, CalendarInstant now) {
		Society s = v.society;
		governance(vm, s, data);
		politics(vm, s, data);
		organizations(vm, s, data);
		culture(vm, v, s);
		faith(vm, s, data);
		holidays(vm, s, now);
		establishments(vm, s, data);
	}

	private static void governance(ViewModel vm, @Nullable Society s, WorldData data) {
		vm.tab("Governance");
		if (s == null) {
			vm.text(NONE);
			return;
		}
		Governance g = s.governance;
		vm.header(g.type.displayName());
		vm.text(g.type.description());
		ref(vm, g.title(), g.leader, data, "vacant");
		if (g.since != null && g.leader != null) {
			vm.kv("In office since", g.since);
		}
		vm.kv("Legitimacy", Views.bar(g.legitimacy) + "  (" + (g.legitimacy >= 65 ? "secure" : g.legitimacy >= 40 ? "accepted" : g.legitimacy >= 25 ? "grumbling" : "in danger") + ")");
		if (g.nextElection != null) {
			vm.kv("Next election", g.nextElection + (g.termYears > 0 ? "  (every " + g.termYears + " years)" : ""));
		}
		if (!g.council.isEmpty()) {
			vm.header(g.councilName != null ? g.councilName : "Council");
			for (Ref r : g.council) {
				ref(vm, "", r, data, "");
			}
		}
		vm.header("Policies (0 = none, 100 = all-out)");
		for (Governance.Policy p : Governance.Policy.values()) {
			vm.kv(p.displayName(), Views.bar(g.policy(p)));
		}
		vm.header("Laws");
		if (g.laws.isEmpty()) {
			vm.text("No laws beyond custom.");
		}
		for (Governance.Law l : g.laws) {
			if (l.repealed == null) {
				vm.kv(l.name, l.text);
				vm.kv("", "since " + l.enacted + (l.by != null ? ", by " + l.by.name : "") + (l.why != null ? ", " + l.why : ""));
			}
		}
		for (Governance.Law l : g.laws) {
			if (l.repealed != null) {
				vm.kv(l.name + " (repealed " + l.repealed + ")", l.text);
			}
		}
		if (!g.terms.isEmpty()) {
			vm.header("Leaders, most recent first");
			for (int i = g.terms.size() - 1; i >= 0; i--) {
				Governance.Term t = g.terms.get(i);
				String span = t.from + "–" + (t.to != null ? t.to : "now") + (t.ended != null ? "  (" + t.ended + ")" : "");
				ref(vm, t.title, t.person, data, "", "  ·  " + span);
			}
		}
	}

	private static void politics(ViewModel vm, @Nullable Society s, WorldData data) {
		vm.tab("Politics");
		if (s == null) {
			vm.text(NONE);
			return;
		}
		vm.header("What the village argues about");
		if (s.issues.isEmpty()) {
			vm.text("Nothing much; it's a quiet time.");
		}
		for (Issue i : s.issues) {
			vm.kv(i.title, i.text);
			vm.kv("", "heat " + Math.round(i.heat) + "/100, since " + i.since
					+ (i.supporters.isEmpty() ? "" : "; for: " + String.join(", ", i.supporters.stream().map(s::partyName).toList()))
					+ (i.opponents.isEmpty() ? "" : "; against: " + String.join(", ", i.opponents.stream().map(s::partyName).toList())));
		}
		vm.header("Alliances, rivalries and feuds");
		if (s.ties.isEmpty()) {
			vm.text("None to speak of.");
		}
		for (Tie t : s.ties) {
			vm.kv(t.kind.displayName(), s.partyName(t.a) + " and " + s.partyName(t.b) + (t.about != null ? ", over " + t.about : "") + " (since " + t.since + ")");
		}
		vm.header("Factions");
		boolean any = false;
		for (Organization o : s.organizations) {
			if (o.kind == Organization.Kind.FACTION && o.active()) {
				any = true;
				vm.kv(o.name, o.purpose + "  (" + o.members.size() + " members, influence " + Math.round(o.influence) + ")");
			}
		}
		if (!any) {
			vm.text("No organised factions yet.");
		}
	}

	private static void organizations(ViewModel vm, @Nullable Society s, WorldData data) {
		vm.tab("Guilds & Groups");
		if (s == null) {
			vm.text(NONE);
			return;
		}
		if (s.organizations.isEmpty()) {
			vm.text("No guilds or groups have formed yet.");
		}
		for (Organization.Kind kind : Organization.Kind.values()) {
			for (Organization o : s.organizations) {
				if (o.kind != kind) {
					continue;
				}
				vm.header(o.name + "  ·  " + o.kind.displayName() + (o.active() ? "" : "  (disbanded " + o.dissolved + ")"));
				vm.text(o.purpose);
				if (o.motto != null) {
					vm.kv("Motto", "\"" + o.motto + "\"");
				}
				ref(vm, o.title(), o.leader, data, "none");
				ref(vm, "Founded " + o.founded + " by", o.founder, data, "unknown");
				vm.kv("Influence", Views.bar(o.influence));
				Establishment hall = s.establishment(o.hall);
				if (hall != null) {
					vm.kv("Meets at", hall.name);
				}
				Faith f = s.faith(o.faith);
				if (f != null) {
					vm.kv("Serves", f.name);
				}
				if (!o.members.isEmpty()) {
					vm.kv("Members", String.valueOf(o.members.size()));
					for (Ref r : o.members) {
						ref(vm, "", r, data, "");
					}
				}
			}
		}
	}

	private static void culture(ViewModel vm, Village v, @Nullable Society s) {
		vm.tab("Culture");
		vm.kv("Culture", akru.villagers.content.CultureRegistry.get(v.cultureId).displayName());
		if (s == null) {
			vm.text(NONE);
			return;
		}
		Customs c = s.customs;
		vm.header("What they hold dear");
		for (CultureValue value : c.ranked()) {
			vm.kv(value.displayName(), Views.bar(c.value(value) * 100) + "   " + value.description());
		}
		vm.header("Attitudes");
		vm.kv("Outsiders", Customs.attitude(c.outsiders, "Wary of strangers", "Polite but reserved", "Welcoming"));
		vm.kv("Trade", Customs.attitude(c.trade, "Self-sufficient; distrust traders", "Trade when needed", "Keen traders"));
		vm.kv("Violence", Customs.attitude(c.violence, "Abhor violence", "Fight only when they must", "Quick to fight"));
		vm.header("Customs");
		kvIf(vm, "Greeting", c.greeting);
		kvIf(vm, "Partnership", c.marriage);
		kvIf(vm, "Funerals", c.funeral);
		kvIf(vm, "Inheritance", c.inheritance);
		kvIf(vm, "Coming of age", c.comingOfAge);
		kvIf(vm, "Dress", c.dress);
		if (!c.foods.isEmpty()) {
			vm.kv("Favourite foods", String.join(", ", c.foods));
		}
		for (String t : c.taboos) {
			vm.kv("Taboo", t);
		}
		if (!c.sayings.isEmpty()) {
			vm.header("Sayings");
			for (String saying : c.sayings) {
				vm.text("\"" + saying + "\"");
			}
		}
	}

	private static void faith(ViewModel vm, @Nullable Society s, WorldData data) {
		vm.tab("Faith");
		if (s == null) {
			vm.text(NONE);
			return;
		}
		if (s.faiths.isEmpty()) {
			vm.text("No faith is practised here.");
		}
		List<Faith> faiths = new ArrayList<>(s.faiths);
		faiths.sort(Comparator.comparingDouble((Faith f) -> -f.share));
		for (Faith f : faiths) {
			vm.header(f.name + "  ·  " + Math.round(f.share * 100) + "% of villagers");
			if (f.description != null) {
				vm.text(f.description);
			}
			vm.kv("Reveres", f.focus.text());
			kvIf(vm, "Symbol", f.symbol);
			kvIf(vm, "Worship", f.worship);
			vm.kv("Devotion", Views.bar(f.devotion));
			ref(vm, f.clergyTitle, f.head, data, "none");
			Faith parent = s.faith(f.splitFrom);
			if (parent != null) {
				ref(vm, "Split from " + parent.name + " in " + f.founded + ", taught by", f.founder, data, "unknown");
			} else if (f.founded != null) {
				vm.kv("Practised here since", f.founded);
			}
			for (String t : f.tenets) {
				vm.kv("Tenet", t);
			}
			for (String t : f.taboos) {
				vm.kv("Forbidden", t);
			}
			for (Festival fe : s.festivals) {
				if (f.key != null && f.key.equals(fe.faith)) {
					vm.kv("Holy day", fe.name + " (" + whenText(fe) + ")");
				}
			}
			for (Establishment e : s.establishments) {
				if (f.key != null && f.key.equals(e.faith) && e.open()) {
					vm.kv("Place of worship", e.name);
				}
			}
		}
	}

	private static void holidays(ViewModel vm, @Nullable Society s, CalendarInstant now) {
		vm.tab("Holidays");
		if (s == null) {
			vm.text(NONE);
			return;
		}
		if (s.festivals.isEmpty()) {
			vm.text("No holidays are kept here yet.");
		}
		List<Festival> sorted = new ArrayList<>(s.festivals);
		sorted.removeIf(f -> !f.valid());
		sorted.sort(Comparator.comparingInt(f -> f.daysUntil(now)));
		vm.header("Coming up");
		for (Festival f : sorted) {
			int days = f.daysUntil(now);
			String when = f.isOn(now) ? "★ on now ★" : days == 0 ? "today" : "in " + days + " day" + (days == 1 ? "" : "s");
			vm.kv(f.name, whenText(f) + "  ·  " + when);
		}
		for (Festival f : sorted) {
			vm.header(f.name + "  ·  " + f.kind.displayName());
			vm.kv("When", whenText(f) + (f.days > 1 ? ", " + f.days + " days" : ""));
			if (f.description != null) {
				vm.text(f.description);
			}
			for (String c : f.customs) {
				vm.kv("Custom", c);
			}
			kvIf(vm, "Origin", f.origin);
			Faith faith = s.faith(f.faith);
			if (faith != null) {
				vm.kv("Faith", faith.name);
			}
			if (f.since != null) {
				vm.kv("Kept since", f.since);
			}
		}
	}

	private static void establishments(ViewModel vm, @Nullable Society s, WorldData data) {
		vm.tab("Establishments");
		if (s == null) {
			vm.text(NONE);
			return;
		}
		vm.todo("These are recorded in the village's history; Phase 2 adds matching buildings to the world.");
		if (s.establishments.isEmpty()) {
			vm.text("No establishments yet.");
		}
		for (boolean open : new boolean[]{true, false}) {
			boolean header = false;
			for (Establishment e : s.establishments) {
				if (e.open() != open) {
					continue;
				}
				if (!header && !open) {
					vm.header("Gone, closed or in ruins");
				}
				header = true;
				vm.header(e.name + "  ·  " + e.kind.displayName() + (open ? "" : "  (" + e.status.displayName().toLowerCase() + (e.closed != null ? " since " + e.closed : "") + ")"));
				if (e.description != null) {
					vm.text(e.description);
				}
				if (open && e.kind.keeperTitle() != null) {
					ref(vm, e.kind.keeperTitle(), e.keeper, data, "nobody at present");
				}
				ref(vm, "Founded " + e.founded + (e.founder != null ? " by" : ""), e.founder, data, "");
				Organization o = s.organization(e.organization);
				if (o != null) {
					vm.kv("Belongs to", o.name);
				}
			}
		}
	}

	/** Earlier history: the village's past lines and its society's events, newest first. */
	static List<String> earlierHistory(Village v) {
		List<String[]> lines = new ArrayList<>();
		for (String line : v.past) {
			lines.add(new String[]{line, line});
		}
		if (v.society != null) {
			for (HistoricalEvent e : v.society.events) {
				lines.add(new String[]{e.date + " ", e.line()});
			}
		}
		lines.sort(Comparator.comparingDouble((String[] l) -> -order(l[0])));
		return lines.stream().map(l -> l[1]).toList();
	}

	private static double order(String line) {
		int sp = line.indexOf(' ');
		try {
			CalendarDate d = CalendarDate.parse(sp > 0 ? line.substring(0, sp) : line);
			return d.year() * 4 + d.season().ordinal() + d.day() / 1000.0;
		} catch (RuntimeException e) {
			return -1e9;
		}
	}

	/** A villager's place in their village's society (for their Allegiances tab). */
	static void villager(ViewModel vm, VillagerProfile p, WorldData data) {
		Village v = data.village(p.villageId >= 0 ? p.villageId : p.birthVillageId);
		if (v == null || v.society == null) {
			vm.text("Their village has no recorded society yet.");
			return;
		}
		Society s = v.society;
		Faith f = s.faith(p.faith);
		vm.kv("Faith", f != null ? f.name : "none recorded");
		List<String> roles = s.rolesOf(p.profileId.toString());
		vm.header("In " + v.name);
		if (roles.isEmpty()) {
			vm.text("No office, guild or group.");
		}
		for (String role : roles) {
			vm.text(role);
		}
	}

	// ------------------------------------------------------------------ helpers

	private static void ref(ViewModel vm, String label, @Nullable Ref r, WorldData data, String ifNone) {
		ref(vm, label, r, data, ifNone, "");
	}

	private static void ref(ViewModel vm, String label, @Nullable Ref r, WorldData data, String ifNone, String suffix) {
		if (r == null) {
			if (!ifNone.isEmpty()) {
				vm.kv(label, ifNone);
			}
			return;
		}
		VillagerProfile p = null;
		if (r.id != null) {
			try {
				p = data.profile(UUID.fromString(r.id));
			} catch (IllegalArgumentException ignored) {
				// a name only
			}
		}
		String name = (p != null ? p.displayName() : r.name) + (p != null && !p.isAlive() ? " (†)" : "") + suffix;
		if (p != null) {
			vm.kvLink(label, name, ViewKind.VILLAGER_PROFILE, p.profileId.toString());
		} else {
			vm.kv(label, name);
		}
	}

	private static void kvIf(ViewModel vm, String key, @Nullable String value) {
		if (value != null && !value.isBlank()) {
			vm.kv(key, value);
		}
	}

	private static String whenText(Festival f) {
		return f.season() == null ? "?" : f.season().displayName() + " " + f.day();
	}
}
