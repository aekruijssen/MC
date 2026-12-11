package akru.villagers.village;

import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.villager.VillagerProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Gathers a village's stats from the world and its people (the maths is in {@link VillageStats}). */
public final class VillageReport {
	private VillageReport() {
	}

	public static List<VillageStats.Stat> stats(net.minecraft.server.MinecraftServer server, Village v, WorldData data, CalendarInstant now,
			List<VillagerProfile> members) {

		List<VillageStats.Member> in = new ArrayList<>();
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
			in.add(new VillageStats.Member(p.mood.typicalScore(), needs, p.homeQuality, primary == null ? 0 : p.skills.get(primary),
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
		return VillageStats.compute(new VillageStats.Inputs(in, v.society, violent, age, golem, v.economy));
	}
}
