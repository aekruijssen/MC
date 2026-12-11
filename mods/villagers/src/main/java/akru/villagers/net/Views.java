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

import akru.villagers.villager.FamilyTree;
import akru.villagers.villager.GrowthLogic;
import akru.villagers.villager.VillagerHooks;
import akru.villagers.villager.VillagerSimulation;
import akru.villagers.villager.ai.Intent;
import akru.villagers.villager.goals.GoalProgressInputs;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.Request;
import akru.villagers.villager.knowledge.Fact;
import akru.villagers.villager.knowledge.Knowledge;
import akru.villagers.villager.ai.DecisionMaker;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.JobRank;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.social.Memory;
import akru.villagers.villager.social.Relationship;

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
		String subtitle = "Born " + date(p.birth) + " · " + p.lifeStage(now).stage().displayName()
				+ (p.isAlive() ? (p.hasMind() ? " · " + p.mood.displayName() : "") : " · " + statusText(p.status));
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

		vm.header("Right now");
		if (p.hasMind() && p.isAlive()) {
			vm.kv("Mood", p.mood.displayName());
			for (String reason : p.moodReasons) {
				vm.kv("", reason);
			}
			vm.kv("Doing", doing(p));
			Request req = p.goals.request;
			if (req != null) {
				vm.kv("Asking for", req.delivered + "/" + req.count + " " + VillagerHooks.itemName(req.itemId) + " " + req.reason
						+ (req.rewardEmeralds > 0 ? " (reward: " + req.rewardEmeralds + " emeralds)" : ""));
				vm.text("Sneak + right-click them to talk, hand it over, or give a gift.");
			}
		} else if (!p.hasMind()) {
			vm.text("Not yet observed closely.");
		}

		if (!p.hasMind()) {
			for (String t : List.of("Needs", "Personality", "Skills", "Relationships", "Allegiances", "Goals", "Memories", "Knowledge")) {
				vm.tab(t).text("Not yet observed closely: this villager hasn't been loaded since Phase 1.");
			}
		} else {
			needsTab(vm, p);
			personalityTab(vm, p);
			skillsTab(vm, p, now);
			relationshipsTab(vm, p, data);
			allegiancesTab(vm, p, data);
			goalsTab(vm, p, data);
			memoriesTab(vm, p);
			knowledgeTab(vm, p);
		}

		familyTab(vm, p, data);

		vm.tab("Life History");
		if (p.history.isEmpty() && p.past.isEmpty()) {
			vm.text("Nothing recorded yet.");
		}
		for (int i = p.history.size() - 1; i >= 0; i--) {
			vm.text(p.history.get(i));
		}
		if (!p.past.isEmpty()) {
			vm.header(p.history.isEmpty() ? "Their life" : "Before we knew them");
			for (int i = p.past.size() - 1; i >= 0; i--) {
				vm.text(p.past.get(i));
			}
		}

		vm.tab("Decisions");
		if (p.lastOptions.isEmpty()) {
			vm.text(p.isAlive() ? "No decision made yet (they'll decide on their next update)." : "No longer making decisions.");
		} else {
			vm.kv("Chosen", p.intent.displayName());
			vm.text("Every option is scored from their needs, traits, personality, goals and surroundings:");
			for (DecisionMaker.Option o : p.lastOptions) {
				vm.kv(String.format("%.2f", o.score()), o.intent().displayName() + (o.intent() == p.intent ? "  ◀" : ""));
				vm.kv("", "because: " + String.join(", ", o.reasons()));
			}
		}
		vm.header("Ids");
		vm.kv("Profile id", p.profileId.toString());
		vm.kv("Entity id", p.entityUuid.toString());
		return vm;
	}

	public static ViewModel village(MinecraftServer server, Village v) {
		return village(server, v, null);
	}

	/** @param viewer the player looking, for their own standing */
	public static ViewModel village(MinecraftServer server, Village v, @org.jetbrains.annotations.Nullable java.util.UUID viewer) {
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
		if (v.founded != null) {
			vm.kv("Founded", date(v.founded) + "  (" + dateLong(v.founded) + ")");
		}
		vm.kv("First recorded", date(v.recordedOn));
		vm.kv("Centre", v.center.toShortString() + " (" + prettyId(v.dimension) + ")");
		vm.kv("Bells", String.valueOf(v.bells.size()));
		EconomyViews.overview(vm, v);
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
		vm.header("Moods");
		Map<Mood, Integer> byMood = new EnumMap<>(Mood.class);
		for (VillagerProfile p : members) {
			if (p.hasMind()) {
				byMood.merge(p.mood, 1, Integer::sum);
			}
		}
		for (Mood m : Mood.values()) {
			if (byMood.containsKey(m)) {
				vm.kv(m.displayName(), String.valueOf(byMood.get(m)));
			}
		}
		SocietyViews.overview(vm, v, data, now);
		SocietyViews.stats(vm, server, v, data, now, members);

		vm.tab("Population");
		if (members.isEmpty()) {
			vm.text("No living residents recorded.");
		}
		for (VillagerProfile p : members) {
			vm.link(p.displayName() + "  ·  " + p.lifeStage(now).stage().displayName() + "  ·  " + prettyId(p.profession)
					+ (p.hasMind() ? "  ·  " + p.mood.displayName() : ""),
					ViewKind.VILLAGER_PROFILE, p.profileId.toString());
		}
		List<VillagerProfile> former = data.profiles().stream()
				.filter(p -> p.villageId == v.id && !p.isAlive())
				.sorted(Comparator.comparingDouble((VillagerProfile p) -> p.death != null ? p.death.asSeasons() : p.birth.asSeasons()).reversed())
				.toList();
		if (!v.populationHistory.isEmpty()) {
			vm.header("Population over the years");
			int max = v.populationHistory.values().stream().mapToInt(Integer::intValue).max().orElse(1);
			for (var e : v.populationHistory.entrySet()) {
				int filled = Math.round(e.getValue() * 20f / Math.max(1, max));
				vm.kv("Year " + e.getKey(), "█".repeat(filled) + "  " + e.getValue());
			}
		}
		if (!former.isEmpty()) {
			vm.header("Departed");
			for (VillagerProfile p : former) {
				vm.link(p.displayName() + "  ·  " + statusText(p.status) + (p.death != null ? " " + date(p.death) : ""),
						ViewKind.VILLAGER_PROFILE, p.profileId.toString());
			}
		}

		familiesTab(vm, v, data);

		SocietyViews.tabs(vm, v, data, now);
		EconomyViews.economyTab(vm, v);
		EconomyViews.environmentTab(vm, v, now);
		WorldViews.relationsTab(vm, v, data);
		akru.villagers.player.PlayerViews.requestsTab(vm, v, data);
		akru.villagers.player.PlayerViews.standingTab(vm, v, data, viewer);

		vm.tab("Chronicle");
		List<String> earlier = SocietyViews.earlierHistory(v);
		if (v.chronicle.isEmpty() && earlier.isEmpty()) {
			vm.text("Nothing recorded yet.");
		}
		for (int i = v.chronicle.size() - 1; i >= 0; i--) {
			vm.text(v.chronicle.get(i));
		}
		if (!earlier.isEmpty()) {
			vm.header(v.chronicle.isEmpty() ? "History" : "Earlier history");
			for (String line : earlier) {
				vm.text(line);
			}
		}
		return vm;
	}


	// ---------------------------------------------------------------- villager tabs

	static String bar(float value) {
		int filled = Math.round(value / 10f);
		return "█".repeat(Math.max(0, filled)) + "░".repeat(Math.max(0, 10 - filled)) + "  " + Math.round(value);
	}

	private static void needsTab(ViewModel vm, VillagerProfile p) {
		vm.tab("Needs");
		vm.header("Needs (0 = desperate, 100 = satisfied)");
		for (Need n : Need.values()) {
			vm.kv(n.displayName(), bar(p.needs.get(n)));
		}
		vm.header("Comfort");
		vm.kv("Home quality", Math.round(p.homeQuality) + " / 100");
		vm.kv("Diet variety", Math.round(p.dietVariety() * 100) + "%  (" + String.join(", ", p.recentFoods.stream().map(Views::prettyId).distinct().toList()) + ")");
	}

	private static void personalityTab(ViewModel vm, VillagerProfile p) {
		vm.tab("Personality");
		vm.header("Traits");
		for (Trait t : p.traits) {
			vm.kv(t.displayName(), t.description());
		}
		vm.header("Personality");
		List<String> d = p.personality.describe();
		vm.text(d.isEmpty() ? "Even-tempered and middle-of-the-road." : String.join(", ", d));
		for (Axis a : Axis.values()) {
			float v = p.personality.get(a);
			vm.kv(a.positive() + " / " + a.negative(), String.format("%+.2f", v));
		}
	}

	private static void skillsTab(ViewModel vm, VillagerProfile p, CalendarInstant now) {
		vm.tab("Skills");
		Skill primary = ProfessionSkills.forProfession(p.profession);
		JobRank rank = JobRank.of(primary != null, primary == null ? 0 : p.skills.get(primary));
		vm.header("Work");
		vm.kv("Profession", prettyId(p.profession));
		vm.kv("Rank", rank.displayName() + (primary != null ? " (" + primary.displayName().toLowerCase() + ")" : ""));
		if (p.specialisation != null) {
			vm.kv("Specialisation", p.specialisation);
		}
		if (p.mentor != null) {
			vm.text("Learning from a master (faster progress)");
		}
		LifeStage.Info info = p.lifeStage(now);
		if (GrowthLogic.isRetired(info)) {
			vm.text("Retired: no longer works, but can still teach.");
		} else if (info.stage() == LifeStage.ELDER) {
			vm.text("Works part-time (retires halfway through the Elder stage).");
		} else if (!GrowthLogic.canWork(info)) {
			vm.text(info.stage() == LifeStage.TEENAGER ? "Still playing: apprenticeship starts halfway through the Teenager stage." : "Too young to work.");
		}
		vm.header("Skills");
		for (Skill s : Skill.values()) {
			float v = p.skills.get(s);
			if (v >= 1 || s == primary) {
				vm.kv(s.displayName() + (s == primary ? " ★" : ""), bar(v));
			}
		}
		vm.kv("Trades with players", String.valueOf(p.playerTrades));
		if (primary != null && p.knowledge.techniques(primary.id()) > 0) {
			vm.kv("Techniques known", p.knowledge.techniques(primary.id()) + " (each speeds up learning by "
					+ Math.round(Knowledge.TECHNIQUE_BONUS * 100) + "%)");
		}
	}

	private static void relationshipsTab(ViewModel vm, VillagerProfile p, WorldData data) {
		vm.tab("Relationships");
		var entries = new ArrayList<>(p.relationships.all().entrySet());
		entries.sort((a, b) -> Float.compare(Math.abs(b.getValue().affinity) + (b.getValue().isFamily() ? 200 : 0),
				Math.abs(a.getValue().affinity) + (a.getValue().isFamily() ? 200 : 0)));
		if (entries.isEmpty()) {
			vm.text("Doesn't know anyone well yet.");
		}
		boolean players = false;
		vm.header("Villagers");
		for (var e : entries) {
			Relationship r = e.getValue();
			if (r.isPlayer()) {
				players = true;
				continue;
			}
			VillagerProfile other = data.profile(e.getKey());
			String name = other != null ? other.displayName() + (other.isAlive() ? "" : " †") : r.name;
			String text = name + "  ·  " + r.label() + "  ·  " + feeling(r);
			if (other != null) {
				vm.link(text, ViewKind.VILLAGER_PROFILE, other.profileId.toString());
			} else {
				vm.text(text);
			}
		}
		if (players) {
			vm.header("Players");
			for (var e : entries) {
				Relationship r = e.getValue();
				if (r.isPlayer()) {
					vm.text(r.name + "  ·  " + r.label() + "  ·  " + feeling(r));
				}
			}
		}
	}

	static String feeling(Relationship r) {
		return String.format("affinity %+d, trust %d, knows them %d%%", Math.round(r.affinity), Math.round(r.trust), Math.round(r.familiarity));
	}

	private static void allegiancesTab(ViewModel vm, VillagerProfile p, WorldData data) {
		vm.tab("Allegiances");
		long family = p.relationships.all().values().stream().filter(Relationship::isFamily).count();
		vm.kv("Family", family + " close relative" + (family == 1 ? "" : "s"));
		Village v = data.village(p.villageId);
		vm.kv("Village", v != null ? v.name : "none");
		vm.kv("Culture", CultureRegistry.get(p.cultureId).displayName());
		SocietyViews.villager(vm, p, data);
		vm.todo("Kingdom and belief loyalties: Phase 3");
	}

	private static String doing(VillagerProfile p) {
		if (p.intent == Intent.PURSUE_GOAL && p.goalAction != null) {
			return p.goalAction.displayName() + (p.goalTargetName != null ? " (" + p.goalTargetName + ")" : "")
					+ ", to " + p.goals.describe(p.focusGoal).toLowerCase();
		}
		if (p.intent == Intent.FOLLOW_ROUTINE && p.duty != akru.villagers.villager.Duties.Duty.NONE) {
			return String.format(p.duty.displayName(), p.dutyName == null ? "their place" : p.dutyName);
		}
		return p.intent.displayName();
	}

	private static void goalsTab(ViewModel vm, VillagerProfile p, WorldData data) {
		vm.tab("Goals");
		vm.header("Right now");
		vm.text(doing(p));
		if (p.focusGoal != null && p.goalAction != null) {
			vm.kv("Focus", p.goals.describe(p.focusGoal) + " · " + p.goalAction.displayName().toLowerCase()
					+ (p.intent == Intent.PURSUE_GOAL ? "" : " (when their needs allow)"));
		}
		vm.header("Life goals");
		if (p.goals.isEmpty()) {
			vm.text("Too young for life goals yet (chosen as a Teenager).");
		}
		GoalProgressInputs in = VillagerSimulation.goalInputs(p, data, ProfessionSkills.forProfession(p.profession));
		for (LifeGoal g : p.goals.active()) {
			vm.kv(p.goals.describe(g), bar(p.goals.progress(g, in) * 100f) + "%");
		}
		for (LifeGoal g : p.goals.achieved()) {
			vm.text("● " + g.displayName() + " (achieved)");
		}
		Goals.Justice j = p.goals.justice;
		if (j != null && p.goals.active().contains(LifeGoal.SEEK_JUSTICE)) {
			vm.header("Justice");
			vm.text(j.againstPlayer()
					? j.targetName() + " killed " + j.forName() + ". They will make peace once " + j.targetName() + " makes amends (help and gifts)."
					: "The " + j.targetName() + " that killed " + j.forName() + " must pay: " + j.kills() + "/" + Goals.Justice.KILLS_NEEDED + " slain near them.");
		}
		vm.header("Request to players");
		Request req = p.goals.request;
		if (req == null) {
			vm.text("Not asking for anything right now.");
		} else {
			vm.kv("Wants", req.count + " " + VillagerHooks.itemName(req.itemId) + " " + req.reason);
			vm.kv("Delivered", req.delivered + " / " + req.count);
			vm.kv("For", "their goal: " + p.goals.describe(req.goal).toLowerCase());
			vm.kv("Reward", req.rewardEmeralds > 0 ? req.rewardEmeralds + " emeralds" : (req.onlyFrom != null ? "forgiveness" : "gratitude"));
			vm.kv("Asked on", date(req.created));
			vm.text("Sneak + right-click them while holding it to hand it over.");
		}
	}

	private static void knowledgeTab(ViewModel vm, VillagerProfile p) {
		vm.tab("Knowledge");
		vm.kv("People they know", String.valueOf(p.relationships.all().values().stream().filter(r -> r.familiarity >= 15).count())
				+ " (see Relationships)");
		var groups = p.knowledge.byKind();
		for (var e : groups.entrySet()) {
			vm.header(e.getKey().displayName());
			if (e.getValue().isEmpty()) {
				vm.text("None yet.");
			}
			for (Fact f : e.getValue()) {
				vm.kv(date(f.learned()), f.text() + (f.firsthand() ? "" : "  ·  heard from " + f.heardFrom()));
			}
		}
		vm.text("Knowledge passes between villagers when they talk. Gossips share the most.");
		vm.text("News from other villages reaches the whole village along the roads: see the village's Chronicle.");
	}

	private static String lifespan(VillagerProfile p) {
		String out = "b. " + date(p.birth);
		if (p.death != null) {
			out += " – d. " + date(p.death);
		}
		if (p.status == ProfileStatus.MOVED_AWAY) {
			out += ", moved away";
		} else if (p.status == ProfileStatus.ZOMBIFIED) {
			out += ", zombified";
		}
		return out;
	}

	private static void treeLink(ViewModel vm, int depth, String relation, VillagerProfile p) {
		String indent = "    ".repeat(Math.max(0, depth - 1)) + (depth > 1 ? "└ " : "");
		vm.link(indent + relation + ": " + p.displayName() + (p.isAlive() ? "" : " †") + "  (" + lifespan(p) + ")",
				ViewKind.VILLAGER_PROFILE, p.profileId.toString());
	}

	private static void familyTab(ViewModel vm, VillagerProfile p, WorldData data) {
		vm.tab("Family Tree");
		var children = FamilyTree.childrenIndex(data.profiles());
		var ancestors = FamilyTree.ancestors(p, data::profile, 4);
		var siblings = FamilyTree.siblings(p, children);
		var descendants = FamilyTree.descendants(p, children, 3);
		VillagerProfile partner = FamilyTree.partner(p, data::profile);
		vm.header(p.displayName() + "  (" + lifespan(p) + ")");
		if (ancestors.isEmpty() && siblings.isEmpty() && descendants.isEmpty() && partner == null) {
			vm.text("No known family. Use /villagers state generate to give the village a history.");
			return;
		}
		vm.header("Ancestors");
		if (ancestors.isEmpty()) {
			vm.text(p.bornObserved ? "Unknown" : "Unknown (they were here before records began)");
		}
		for (var e : ancestors) {
			treeLink(vm, e.depth(), e.relation(), e.person());
		}
		if (partner != null) {
			vm.header("Partner");
			treeLink(vm, 1, "Partner", partner);
		}
		if (!siblings.isEmpty()) {
			vm.header("Brothers and sisters");
			for (var e : siblings) {
				treeLink(vm, 1, e.relation(), e.person());
			}
		}
		vm.header("Descendants");
		if (descendants.isEmpty()) {
			vm.text("None");
		}
		for (var e : descendants) {
			treeLink(vm, e.depth(), e.relation(), e.person());
		}
	}

	private static void familiesTab(ViewModel vm, Village v, WorldData data) {
		vm.tab("Families");
		List<VillagerProfile> people = data.profiles().stream()
				.filter(p -> p.villageId == v.id || p.birthVillageId == v.id).toList();
		if (people.isEmpty()) {
			vm.text("No families recorded.");
			return;
		}
		var families = FamilyTree.byFamily(people);
		vm.text(families.size() + " family names among " + people.size() + " people, living and past.");
		for (var e : families.entrySet()) {
			List<VillagerProfile> members = e.getValue();
			long living = members.stream().filter(VillagerProfile::isAlive).count();
			vm.header("The " + e.getKey() + " family  ·  " + living + " living, " + (members.size() - living) + " past  ·  "
					+ FamilyTree.generations(members) + " generation" + (FamilyTree.generations(members) == 1 ? "" : "s"));
			for (VillagerProfile m : members) {
				vm.link(m.displayName() + (m.isAlive() ? "" : " †") + "  (" + lifespan(m) + ")", ViewKind.VILLAGER_PROFILE, m.profileId.toString());
			}
		}
	}

	private static void memoriesTab(ViewModel vm, VillagerProfile p) {
		vm.tab("Memories");
		if (p.memories.all().isEmpty()) {
			vm.text("Nothing memorable yet.");
		}
		vm.kv("Effect on mood", String.format("%+d", Math.round(p.memories.moodEffect())));
		List<Memory> list = new ArrayList<>(p.memories.all());
		list.sort((a, b) -> Double.compare(b.when.asSeasons(), a.when.asSeasons()));
		for (Memory m : list) {
			String feeling = m.weight >= 0.4f ? "fond" : m.weight > 0.05f ? "pleasant" : m.weight <= -0.4f ? "painful" : m.weight < -0.05f ? "unpleasant" : "faded";
			vm.kv(date(m.when), m.text + (m.count > 1 ? " (×" + m.count + ")" : "") + "  ·  " + feeling);
		}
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
			case MOVED_AWAY -> "Moved away";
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
