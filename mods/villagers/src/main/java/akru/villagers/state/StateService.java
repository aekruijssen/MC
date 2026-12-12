package akru.villagers.state;

import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.village.Village;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Specialisations;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** What the {@code /villagers state} commands do. */
public final class StateService {
	private StateService() {
	}

	public record Report(List<String> lines) {
	}

	/** Invent a history of {@code years} for one village or all of them. */
	public static Report generate(ServerWorld world, double years, @Nullable Integer villageId, boolean replace, long seed) {
		return generate(world, years, villageId, replace, seed, false);
	}

	/** As above; {@code quiet} skips the backup and the saved state (for villages given a past as they're found). */
	public static Report generate(ServerWorld world, double years, @Nullable Integer villageId, boolean replace, long seed, boolean quiet) {
		WorldData data = WorldData.get(world.getServer());
		List<String> lines = new ArrayList<>();
		List<Village> targets = new ArrayList<>();
		for (Village v : data.villages()) {
			if (villageId != null && v.id != villageId) {
				continue;
			}
			boolean recordedOnly = v.society == null || "recorded".equals(v.society.origin);
			if ((!v.past.isEmpty() || !recordedOnly) && !replace) {
				lines.add(v.name + " already has a history; add 'replace' to make a new one.");
				continue;
			}
			targets.add(v);
		}
		if (targets.isEmpty()) {
			if (villageId != null && data.village(villageId) == null) {
				lines.add("No such village (see /villagers list).");
			} else if (data.villages().isEmpty()) {
				lines.add("No villages recorded yet. Walk near a village first.");
			}
			return new Report(lines);
		}
		if (!quiet) {
			backup(data, lines); // only when something will change
		}
		clearGenerated(data, targets);

		List<HistoryGenerator.VillageInput> inputs = new ArrayList<>();
		for (Village v : targets) {
			Culture culture = CultureRegistry.get(v.cultureId);
			List<HistoryGenerator.Living> living = new ArrayList<>();
			for (UUID id : v.members) {
				VillagerProfile p = data.profile(id);
				if (p != null && p.isAlive()) {
					living.add(new HistoryGenerator.Living(p.profileId.toString(), p.birth, p.givenName, p.familyName, p.profession));
				}
			}
			inputs.add(new HistoryGenerator.VillageInput(v.id, v.name, culture.givenNames(), culture.familyNames(), culture.traitBias(), living,
					culture.society()));
		}
		List<String> professions = new ArrayList<>(ProfessionSkills.all().keySet());
		professions.sort(String::compareTo);
		HistoryGenerator.Options o = new HistoryGenerator.Options(data.calendar.now(), years, VillagersConfig.get().startingYear,
				professions, ProfessionSkills.all(), Specialisations.all(), seed);
		Scenario s = HistoryGenerator.generate(inputs, o);
		ScenarioApplier.Result r = ScenarioApplier.apply(world, s, BlockPos.ORIGIN, false);
		int people = s.villages.stream().mapToInt(v -> v.people.size()).sum();
		lines.add("Gave " + r.villages() + " village(s) a " + (int) years + "-year history: " + people + " people ("
				+ r.bound() + " living, " + r.created() + " from the past).");
		lines.addAll(r.notes());
		try {
			lines.addAll(akru.villagers.world.WorldLife.inventPast(world.getServer(), data, targets, years, replace, seed));
			java.util.Set<Integer> ids = new java.util.HashSet<>();
			targets.forEach(v -> ids.add(v.id));
			s.world = akru.villagers.world.WorldSection.export(data.world, id -> ids.contains(id) ? "village-" + id : null,
					akru.villagers.village.VillageLife.dayIndex(data.calendar.now()), true).toJson();
		} catch (RuntimeException e) {
			lines.add("Couldn't invent the world's past: " + e.getMessage());
		}
		targets.forEach(v -> v.storied = true);
		if (quiet) {
			return new Report(lines);
		}
		try {
			ScenarioIO.write("last-generated", s);
			lines.add("Saved as state 'last-generated' (config/villagers/states).");
		} catch (IOException e) {
			lines.add("Couldn't save the generated state: " + e.getMessage());
		}
		return new Report(lines);
	}

	public static Report export(WorldData data, String name, @Nullable Integer villageId) {
		List<String> lines = new ArrayList<>();
		Scenario s = ScenarioExporter.export(data, name, villageId);
		try {
			var path = ScenarioIO.write(name, s);
			int people = s.villages.stream().mapToInt(v -> v.people.size()).sum();
			lines.add("Exported " + s.villages.size() + " village(s), " + people + " people to " + path.getFileName() + ".");
		} catch (IOException e) {
			lines.add("Export failed: " + e.getMessage());
		}
		return new Report(lines);
	}

	public static Report load(ServerWorld world, String name, BlockPos anchor, boolean spawn) {
		WorldData data = WorldData.get(world.getServer());
		List<String> lines = new ArrayList<>();
		Scenario s;
		try {
			s = ScenarioIO.read(name);
		} catch (IOException e) {
			lines.add("Couldn't read state '" + name + "': " + e.getMessage());
			return new Report(lines);
		} catch (RuntimeException e) {
			lines.add("State '" + name + "' isn't valid JSON: " + e.getMessage());
			return new Report(lines);
		}
		backup(data, lines);
		ScenarioApplier.Result r = ScenarioApplier.apply(world, s, anchor, spawn);
		lines.add("Loaded '" + name + "': " + r.villages() + " village(s), " + r.bound() + " existing villagers updated, "
				+ r.spawned() + " spawned, " + r.created() + " records of the past created.");
		lines.addAll(r.notes());
		return new Report(lines);
	}

	/** Remove history invented for these villages before, so a new one can replace it. */
	static void clearGenerated(WorldData data, List<Village> villages) {
		Set<Integer> ids = new HashSet<>();
		for (Village v : villages) {
			ids.add(v.id);
			v.past.clear();
			v.founded = null;
			v.populationHistory.clear();
			v.society = null;
		}
		Set<UUID> removed = new HashSet<>();
		for (VillagerProfile p : new ArrayList<>(data.profiles())) {
			if (p.generated && (ids.contains(p.villageId) || ids.contains(p.birthVillageId))) {
				removed.add(p.profileId);
				data.removeProfile(p);
			}
		}
		for (VillagerProfile p : data.profiles()) {
			p.parents.removeIf(removed::contains);
			p.relationships.all().keySet().removeIf(removed::contains);
			if (ids.contains(p.villageId)) {
				p.past.clear();
			}
		}
	}

	private static void backup(WorldData data, List<String> lines) {
		String name = "backup-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		try {
			ScenarioIO.write(name, ScenarioExporter.export(data, name, null));
			lines.add("Backed up the current state as '" + name + "'.");
		} catch (IOException e) {
			lines.add("Warning: backup failed (" + e.getMessage() + ").");
		}
	}
}
