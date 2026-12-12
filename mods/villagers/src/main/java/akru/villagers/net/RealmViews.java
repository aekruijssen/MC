package akru.villagers.net;

import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.villager.Duties;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.world.Kingdom;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Screens for what spans villages: realms, cultures, faiths and guilds; and for a single place (an
 * establishment) in a village. Each is linked from the village screen and from the world screen.
 */
public final class RealmViews {
	private RealmViews() {
	}

	// ------------------------------------------------------------------ realms

	@Nullable
	public static ViewModel kingdom(MinecraftServer server, int id) {
		WorldData data = WorldData.get(server);
		Kingdom k = data.world.kingdoms.stream().filter(x -> x.id == id).findFirst().orElse(null);
		if (k == null) {
			return null;
		}
		ViewModel vm = new ViewModel(k.name, "A realm of " + k.members.size() + " villages");
		vm.tab("Overview");
		vm.kvLink("Capital", name(data, k.capital), ViewKind.VILLAGE, String.valueOf(k.capital));
		vm.kv(k.rulerTitle.isEmpty() ? "Ruler" : k.rulerTitle, k.ruler.isEmpty() ? "none" : k.ruler + (k.reignSince.isEmpty() ? "" : ", since " + k.reignSince));
		vm.kv("Founded", k.founded + " (by " + k.how + ")");
		vm.kv("Coin", k.coin);
		vm.kv("Crown's treasury", Math.round(k.treasury) + " emeralds");
		vm.kv("Tax", Math.round(k.taxRate * 100) + "% of each member's treasury a season (last: " + Math.round(k.lastTaxes) + ")");
		if (k.lastRelief > 0) {
			vm.kv("Relief", Math.round(k.lastRelief) + " emeralds sent to hungry members last season");
		}
		int people = 0;
		for (int m : k.members) {
			Village v = data.village(m);
			people += v == null ? 0 : SocietyLife.living(data, v).size();
		}
		vm.kv("People", String.valueOf(people));
		vm.tab("Members");
		for (int m : k.members) {
			Village v = data.village(m);
			if (v == null) {
				continue;
			}
			String leader = v.society == null || v.society.governance.leader == null ? "no leader"
					: v.society.governance.title() + " " + v.society.governance.leader.name;
			vm.kvLink(v.name + (m == k.capital ? " (capital)" : ""), SocietyLife.living(data, v).size() + " people · " + leader, ViewKind.VILLAGE,
					String.valueOf(m));
		}
		vm.tab("Court");
		vm.text("The " + (k.rulerTitle.isEmpty() ? "ruler" : k.rulerTitle) + " holds court with the leaders of the realm's villages.");
		for (int m : k.members) {
			Village v = data.village(m);
			if (v != null && v.society != null && v.society.governance.leader != null) {
				person(vm, data, v.society.governance.title() + " of " + v.name, v.society.governance.leader);
			}
		}
		if (!k.rulers.isEmpty()) {
			vm.header("Who reigned before");
			for (int i = k.rulers.size() - 1; i >= 0; i--) {
				vm.text(k.rulers.get(i));
			}
		}
		vm.tab("History");
		for (int i = k.history.size() - 1; i >= 0; i--) {
			vm.text(k.history.get(i));
		}
		return vm;
	}

	// ------------------------------------------------------------------ cultures

	@Nullable
	public static ViewModel culture(MinecraftServer server, String id) {
		Identifier cid = Identifier.tryParse(id);
		if (cid == null) {
			return null;
		}
		Culture c = CultureRegistry.get(cid);
		WorldData data = WorldData.get(server);
		List<Village> villages = data.villages().stream().filter(v -> cid.equals(v.cultureId)).toList();
		ViewModel vm = new ViewModel("The " + c.displayName() + " culture", villages.size() + " villages known");
		vm.tab("Overview");
		vm.kv("Villager types", String.join(", ", c.villagerTypes().stream().map(t -> t.getPath()).toList()));
		vm.kv("Names", String.join(", ", c.givenNames().stream().limit(8).toList()) + "...");
		vm.kv("Families", String.join(", ", c.familyNames().stream().limit(6).toList()) + "...");
		vm.kv("Villages", String.join(", ", c.settlementRoots().stream().limit(5).toList()) + "... with "
				+ String.join(", ", c.settlementSuffixes().stream().limit(5).toList()));
		if (!c.traitBias().isEmpty()) {
			List<String> leanings = new ArrayList<>();
			c.traitBias().entrySet().stream().sorted(Map.Entry.<akru.villagers.villager.personality.Trait, Double>comparingByValue().reversed()).limit(5)
					.forEach(e -> leanings.add(e.getKey().displayName() + (e.getValue() >= 1 ? "" : " (rarely)")));
			vm.kv("Its people tend to be", String.join(", ", leanings));
		}
		vm.tab("Villages");
		if (villages.isEmpty()) {
			vm.text("No village of this culture is known yet.");
		}
		Map<String, Integer> governments = new LinkedHashMap<>();
		Map<String, Integer> faiths = new LinkedHashMap<>();
		for (Village v : villages) {
			vm.kvLink(v.name, SocietyLife.living(data, v).size() + " people", ViewKind.VILLAGE, String.valueOf(v.id));
			if (v.society != null) {
				governments.merge(v.society.governance.type.displayName(), 1, Integer::sum);
				Faith f = v.society.mainFaith();
				if (f != null) {
					faiths.merge(f.name, 1, Integer::sum);
				}
			}
		}
		vm.tab("Ways");
		vm.header("How its villages are governed");
		governments.forEach((g, n) -> vm.kv(g, n + (n == 1 ? " village" : " villages")));
		vm.header("What its villages believe");
		faiths.forEach((f, n) -> vm.kvLink(f, n + (n == 1 ? " village" : " villages"), ViewKind.FAITH, f));
		return vm;
	}

	// ------------------------------------------------------------------ faiths

	/** A faith across the villages that keep it (faiths of one name are taken to be one faith). */
	@Nullable
	public static ViewModel faith(MinecraftServer server, String name) {
		WorldData data = WorldData.get(server);
		List<Village> villages = new ArrayList<>();
		Faith sample = null;
		int followers = 0;
		for (Village v : data.villages()) {
			if (v.society == null) {
				continue;
			}
			for (Faith f : v.society.faiths) {
				if (f.name != null && f.name.equals(name)) {
					villages.add(v);
					sample = sample == null ? f : sample;
					String key = f.key;
					followers += (int) SocietyLife.living(data, v).stream().filter(p -> key.equals(p.faith)).count();
				}
			}
		}
		if (sample == null) {
			return null;
		}
		ViewModel vm = new ViewModel(name, followers + " followers in " + villages.size() + (villages.size() == 1 ? " village" : " villages"));
		vm.tab("Overview");
		if (sample.description != null) {
			vm.text(sample.description);
		}
		vm.kv("Focus", sample.focus.name().toLowerCase().replace('_', ' '));
		vm.kv("Clergy", sample.clergyTitle);
		if (sample.symbol != null) {
			vm.kv("Symbol", sample.symbol);
		}
		if (sample.worship != null) {
			vm.kv("Worship", sample.worship);
		}
		if (!sample.tenets.isEmpty()) {
			vm.header("Tenets");
			sample.tenets.forEach(vm::text);
		}
		if (!sample.taboos.isEmpty()) {
			vm.header("Taboos");
			sample.taboos.forEach(vm::text);
		}
		vm.tab("Villages");
		for (Village v : villages) {
			for (Faith f : v.society.faiths) {
				if (name.equals(f.name)) {
					vm.kvLink(v.name, Math.round(f.share * 100) + "% follow it · devotion " + Math.round(f.devotion) + " · "
							+ (f.head == null ? "no " + f.clergyTitle.toLowerCase() : f.clergyTitle + " " + f.head.name), ViewKind.VILLAGE, String.valueOf(v.id));
				}
			}
		}
		return vm;
	}

	// ------------------------------------------------------------------ guilds

	/** The guilds of one craft, across the villages. */
	@Nullable
	public static ViewModel guild(MinecraftServer server, String craft) {
		WorldData data = WorldData.get(server);
		ViewModel vm = new ViewModel("The " + craft + " guilds", "Guilds of the " + craft + " trade across the villages");
		vm.tab("Guilds");
		int n = 0;
		int members = 0;
		for (Village v : data.villages()) {
			if (v.society == null) {
				continue;
			}
			for (Organization o : v.society.organizations) {
				if (o.kind == Organization.Kind.GUILD && o.active() && craft.equalsIgnoreCase(o.craft)) {
					n++;
					members += o.members.size();
					vm.kvLink(o.name + " of " + v.name, o.members.size() + " members · " + (o.leader == null ? "no master" : o.kind.leaderTitle() + " " + o.leader.name)
							+ " · influence " + Math.round(o.influence), ViewKind.VILLAGE, String.valueOf(v.id));
					if (o.motto != null) {
						vm.text("\"" + o.motto + "\"");
					}
				}
			}
		}
		if (n == 0) {
			return null;
		}
		vm.tab("The trade");
		vm.kv("Guilds", String.valueOf(n));
		vm.kv("Members", String.valueOf(members));
		List<String> makers = new ArrayList<>();
		for (VillagerProfile p : data.profiles()) {
			if (p.isAlive() && p.profession != null && p.profession.toLowerCase().contains(craft.toLowerCase())) {
				makers.add(p.displayName());
			}
		}
		if (!makers.isEmpty()) {
			vm.kv("Of the trade", makers.size() + " villagers");
		}
		return vm;
	}

	// ------------------------------------------------------------------ a place

	/** One of a village's establishments, by "villageId:key". */
	@Nullable
	public static ViewModel establishment(MinecraftServer server, String target) {
		WorldData data = WorldData.get(server);
		int colon = target.indexOf(':');
		if (colon < 0) {
			return null;
		}
		Village v = data.village(Integer.parseInt(target.substring(0, colon)));
		String key = target.substring(colon + 1);
		Society s = v == null ? null : v.society;
		Establishment e = s == null ? null : s.establishments.stream().filter(x -> key.equals(x.key)).findFirst().orElse(null);
		if (e == null) {
			return null;
		}
		ViewModel vm = new ViewModel(e.name, e.kind.displayName() + " in " + v.name);
		vm.tab("Overview");
		vm.kvLink("Village", v.name, ViewKind.VILLAGE, String.valueOf(v.id));
		vm.kv("Status", e.status.displayName() + (e.closed != null ? " (" + e.closed + ")" : ""));
		if (e.description != null) {
			vm.text(e.description);
		}
		if (e.founded != null) {
			vm.kv("Founded", e.founded);
		}
		if (e.founder != null) {
			person(vm, data, "Founder", e.founder);
		}
		if (e.keeper != null) {
			person(vm, data, e.kind.keeperTitle() == null ? "Keeper" : e.kind.keeperTitle(), e.keeper);
		} else if (e.kind.keeperTitle() != null && e.open()) {
			vm.kv(e.kind.keeperTitle(), "none yet");
		}
		if (e.organization != null) {
			Organization o = s.organization(e.organization);
			if (o != null) {
				if (o.kind == Organization.Kind.GUILD && o.craft != null) {
					vm.kvLink("Belongs to", o.name, ViewKind.GUILD, o.craft);
				} else {
					vm.kv("Belongs to", o.name);
				}
			}
		}
		if (e.faith != null) {
			Faith f = s.faith(e.faith);
			if (f != null) {
				vm.kvLink("Faith", f.name, ViewKind.FAITH, f.name);
			}
		}
		vm.tab("Who works here");
		akru.villagers.village.build.Building b = akru.villagers.village.build.Places.of(e, v.buildings);
		List<VillagerProfile> staff = new ArrayList<>();
		if (b != null) {
			for (VillagerProfile p : SocietyLife.living(data, v)) {
				if (Duties.workplaces(p.profession).contains(b.kind) && (e.keeper == null || !e.keeper.is(p.profileId.toString()))) {
					staff.add(p);
				}
			}
		}
		staff.sort(Comparator.comparing(VillagerProfile::displayName));
		if (b == null) {
			vm.text("There's no building for it yet.");
		} else if (staff.isEmpty()) {
			vm.text("No one else works here.");
		}
		for (VillagerProfile p : staff) {
			vm.link(p.displayName() + " (" + akru.villagers.villager.ChatterLife.profession(p.profession) + ")", ViewKind.VILLAGER_PROFILE,
					p.profileId.toString());
		}
		return vm;
	}

	// ------------------------------------------------------------------ the world's tabs

	/** Tabs for the world screen: realms, cultures, faiths and guilds, each linked to its own screen. */
	public static void worldTabs(ViewModel vm, WorldData data) {
		vm.tab("Realms");
		if (data.world.kingdoms.isEmpty()) {
			vm.text("No realms yet. A village with vassals enough proclaims one; allies who trust each other may swear fealty and found one.");
		}
		for (Kingdom k : data.world.kingdoms) {
			vm.kvLink(k.name, k.members.size() + " villages · " + (k.ruler.isEmpty() ? "capital " + name(data, k.capital) : k.rulerTitle + " " + k.ruler),
					ViewKind.KINGDOM, String.valueOf(k.id));
		}
		vm.tab("Cultures");
		Map<Identifier, Integer> cultures = new LinkedHashMap<>();
		for (Village v : data.villages()) {
			if (v.cultureId != null) {
				cultures.merge(v.cultureId, 1, Integer::sum);
			}
		}
		cultures.forEach((id, n) -> vm.kvLink(CultureRegistry.get(id).displayName(), n + (n == 1 ? " village" : " villages"), ViewKind.CULTURE,
				id.toString()));
		vm.tab("Faiths");
		Map<String, Integer> faiths = new LinkedHashMap<>();
		Map<String, Integer> guilds = new LinkedHashMap<>();
		for (Village v : data.villages()) {
			if (v.society == null) {
				continue;
			}
			for (Faith f : v.society.faiths) {
				if (f.name != null) {
					faiths.merge(f.name, 1, Integer::sum);
				}
			}
			for (Organization o : v.society.organizations) {
				if (o.kind == Organization.Kind.GUILD && o.active() && o.craft != null) {
					guilds.merge(o.craft, 1, Integer::sum);
				}
			}
		}
		if (faiths.isEmpty()) {
			vm.text("No faiths known yet.");
		}
		faiths.forEach((f, n) -> vm.kvLink(f, n + (n == 1 ? " village" : " villages"), ViewKind.FAITH, f));
		vm.tab("Guilds");
		if (guilds.isEmpty()) {
			vm.text("No guilds known yet.");
		}
		guilds.forEach((c, n) -> vm.kvLink(capital(c), n + (n == 1 ? " guild" : " guilds"), ViewKind.GUILD, c));
	}

	// ------------------------------------------------------------------ helpers

	static String name(WorldData data, int village) {
		Village v = data.village(village);
		return v == null ? "a lost village" : v.name;
	}

	static void person(ViewModel vm, WorldData data, String label, Ref r) {
		VillagerProfile p = null;
		try {
			p = r.id == null ? null : data.profile(UUID.fromString(r.id));
		} catch (IllegalArgumentException ignored) {
			// a player, or a name from a state file
		}
		if (p != null) {
			vm.kvLink(label, p.displayName() + (p.isAlive() ? "" : " (gone)"), ViewKind.VILLAGER_PROFILE, p.profileId.toString());
		} else {
			vm.kv(label, r.name);
		}
	}

	static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}
}
