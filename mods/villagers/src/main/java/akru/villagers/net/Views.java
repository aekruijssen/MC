package akru.villagers.net;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.core.season.SeasonService;
import akru.villagers.village.Village;
import akru.villagers.village.VillageOrigin;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Builds the tabbed views for villagers and villages. Tabs for later phases show what's planned. */
public final class Views {
	private Views() {
	}

	public static String date(CalendarInstant i) {
		return i.toDate(VillagersConfig.get().startingYear).format();
	}

	public static String dateLong(CalendarInstant i) {
		return i.toDate(VillagersConfig.get().startingYear).formatLong();
	}

	public static String stageText(VillagerProfile p, CalendarInstant now) {
		LifeStage.Info info = p.lifeStage(now);
		return info.stage().displayName() + " (" + info.progressPercent() + "% through)";
	}

	public static ViewModel villager(MinecraftServer server, VillagerProfile p) {
		WorldData data = WorldData.get(server);
		CalendarInstant now = data.calendar.now();
		String subtitle = "Born " + date(p.birth) + " · " + p.lifeStage(now).stage().displayName() + (p.isAlive() ? "" : " · " + statusText(p.status));
		ViewModel vm = new ViewModel(p.displayName(), subtitle);

		vm.tab("Overview");
		vm.header("Identity");
		vm.kv("Name", p.fullName());
		if (p.nickname != null) {
			vm.kv("Known as", p.nickname);
		}
		vm.kv("Born", date(p.birth) + "  (" + dateLong(p.birth) + ")" + (p.bornObserved ? "" : ", estimated"));
		vm.kv("Life stage", stageText(p, now));
		vm.kv("Status", statusText(p.status));
		if (p.death != null) {
			vm.kv("Died", date(p.death) + (p.deathCause != null ? ": " + p.deathCause : ""));
		}
		vm.kv("Culture", CultureRegistry.get(p.cultureId).displayName());
		vm.kv("Profession", prettyId(p.profession));
		vm.kv("Villager type", prettyId(p.villagerType));

		vm.header("Home");
		Village v = data.village(p.villageId);
		if (v != null) {
			vm.kvLink("Village", v.name, ViewKind.VILLAGE, String.valueOf(v.id));
		} else {
			vm.kv("Village", "none (wanderer)");
		}
		Village bv = data.village(p.birthVillageId);
		if (bv != null) {
			vm.kvLink("Birthplace", bv.name, ViewKind.VILLAGE, String.valueOf(bv.id));
		}
		vm.kv("Last seen", p.lastKnownPos.toShortString() + " (" + prettyId(p.dimension) + ")");

		vm.header("Family");
		if (p.parents.isEmpty()) {
			vm.text("Parents unknown");
		}
		for (var parentId : p.parents) {
			VillagerProfile parent = data.profile(parentId);
			if (parent != null) {
				vm.kvLink("Parent", parent.displayName(), ViewKind.VILLAGER_PROFILE, parent.profileId.toString());
			}
		}
		for (VillagerProfile other : data.profiles()) {
			if (other.parents.contains(p.profileId)) {
				vm.kvLink("Child", other.displayName() + " (born " + date(other.birth) + ")", ViewKind.VILLAGER_PROFILE, other.profileId.toString());
			}
		}

		vm.tab("Needs").todo("Needs (hunger, rest, warmth, security, belonging, respect, fulfilment, comfort): Phase 1");
		vm.tab("Personality").todo("Personality axes and traits: Phase 1");
		vm.tab("Skills").todo("Skills, job rank, apprenticeship and knowledge: Phase 1");
		vm.tab("Relationships").todo("Friends, rivals, family ties and player standing: Phase 1");
		vm.tab("Allegiances").todo("Family, guild, faction, village, culture and kingdom loyalties: Phase 1-3");
		vm.tab("Goals").todo("Short-term and life goals: Phase 1");
		vm.tab("Memories").todo("Remembered events with emotional weight: Phase 1");

		vm.tab("Life History");
		if (p.history.isEmpty()) {
			vm.text("Nothing recorded yet.");
		}
		for (int i = p.history.size() - 1; i >= 0; i--) {
			vm.text(p.history.get(i));
		}

		vm.tab("Decisions");
		vm.todo("Current action and why (utility scores): Phase 1");
		vm.kv("Profile id", p.profileId.toString());
		vm.kv("Entity id", p.entityUuid.toString());
		return vm;
	}

	public static ViewModel village(MinecraftServer server, Village v) {
		WorldData data = WorldData.get(server);
		CalendarInstant now = data.calendar.now();
		List<VillagerProfile> members = new ArrayList<>();
		for (var id : v.members) {
			VillagerProfile p = data.profile(id);
			if (p != null && p.isAlive()) {
				members.add(p);
			}
		}
		members.sort(Comparator.comparing((VillagerProfile p) -> p.lifeStage(now).stage()).reversed().thenComparing(VillagerProfile::displayName));

		ViewModel vm = new ViewModel(v.name, CultureRegistry.get(v.cultureId).displayName() + " village · population " + members.size());

		vm.tab("Overview");
		vm.header("Village");
		vm.kv("Name", v.name);
		vm.kv("Culture", CultureRegistry.get(v.cultureId).displayName());
		vm.kv("Origin", originText(v));
		vm.kv("First recorded", date(v.recordedOn));
		vm.kv("Centre", v.center.toShortString() + " (" + prettyId(v.dimension) + ")");
		vm.kv("Bells", String.valueOf(v.bells.size()));
		vm.header("Today");
		vm.kv("Date", date(now) + "  (" + dateLong(now) + ")");
		vm.kv("Season length", SeasonService.seasonLength(server.getOverworld()) + " days"
				+ (SeasonService.isSereneSeasonsActive(server.getOverworld()) ? " (set by Serene Seasons)" : ""));
		vm.header("Population");
		vm.kv("Living residents", String.valueOf(members.size()));
		Map<LifeStage, Integer> byStage = new EnumMap<>(LifeStage.class);
		for (VillagerProfile p : members) {
			byStage.merge(p.lifeStage(now).stage(), 1, Integer::sum);
		}
		for (LifeStage s : LifeStage.values()) {
			vm.kv(s.displayName(), String.valueOf(byStage.getOrDefault(s, 0)));
		}
		vm.todo("Village stats (prosperity, happiness, comfort, safety, cohesion…): Phase 2");

		vm.tab("Population");
		if (members.isEmpty()) {
			vm.text("No living residents recorded.");
		}
		for (VillagerProfile p : members) {
			vm.link(p.displayName() + "  ·  " + p.lifeStage(now).stage().displayName() + "  ·  " + prettyId(p.profession),
					ViewKind.VILLAGER_PROFILE, p.profileId.toString());
		}
		List<VillagerProfile> former = data.profiles().stream()
				.filter(p -> p.villageId == v.id && !p.isAlive())
				.sorted(Comparator.comparing(VillagerProfile::displayName))
				.toList();
		if (!former.isEmpty()) {
			vm.header("Departed");
			for (VillagerProfile p : former) {
				vm.link(p.displayName() + "  ·  " + statusText(p.status) + (p.death != null ? " " + date(p.death) : ""),
						ViewKind.VILLAGER_PROFILE, p.profileId.toString());
			}
		}

		vm.tab("Economy").todo("Stockpile, production chains, supply and demand, prices: Phase 2");
		vm.tab("Governance").todo("Leader, government type, policies, legitimacy, elections: Phase 2");
		vm.tab("Factions & Guilds").todo("Guilds, factions and family clans: Phase 2");
		vm.tab("Culture").kv("Culture", CultureRegistry.get(v.cultureId).displayName())
				.todo("Values, customs, festivals: Phase 2");
		vm.tab("Environment").todo("Biome profile, native resources, season effects: Phase 2");
		vm.tab("Buildings").todo("Civic buildings, construction projects: Phase 2");
		vm.tab("Relations").todo("Relations with other villages: Phase 3");

		vm.tab("Chronicle");
		if (v.chronicle.isEmpty()) {
			vm.text("Nothing recorded yet.");
		}
		for (int i = v.chronicle.size() - 1; i >= 0; i--) {
			vm.text(v.chronicle.get(i));
		}
		return vm;
	}

	private static String originText(Village v) {
		return switch (v.origin) {
			case VANILLA -> "Generated village (" + v.structureId + ")";
			case MODDED -> "Modded village (" + v.structureId + ")";
			case PLAYER_BUILT -> "Settlement (no village structure)";
		};
	}

	static String statusText(ProfileStatus s) {
		return switch (s) {
			case ALIVE -> "Alive";
			case ZOMBIFIED -> "Zombified";
			case TRANSFORMED -> "Transformed";
			case DEAD -> "Deceased";
		};
	}

	/** "minecraft:armorer" -> "Armorer", "somemod:tea_maker" -> "Tea maker (somemod)". */
	public static String prettyId(String id) {
		Identifier ident = Identifier.tryParse(id);
		if (ident == null) {
			return id;
		}
		String path = ident.getPath().replace('_', ' ');
		String pretty = path.isEmpty() ? path : Character.toUpperCase(path.charAt(0)) + path.substring(1);
		return ident.getNamespace().equals("minecraft") ? pretty : pretty + " (" + ident.getNamespace() + ")";
	}

	public static boolean isVanillaOrigin(Village v) {
		return v.origin == VillageOrigin.VANILLA;
	}
}
