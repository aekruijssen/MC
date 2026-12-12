package akru.villagers.state;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.Village;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.knowledge.Fact;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.social.Memory;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Writes the current state of villages and their people (living and dead) as a {@link Scenario}. */
public final class ScenarioExporter {
	private ScenarioExporter() {
	}

	/** All villages, or only {@code onlyVillage} if not null. */
	public static Scenario export(WorldData data, String name, @Nullable Integer onlyVillage) {
		Scenario s = new Scenario();
		s.name = name;
		s.description = "Exported state";
		s.date = date(data.calendar.now());
		for (Village v : data.villages()) {
			if (onlyVillage != null && v.id != onlyVillage) {
				continue;
			}
			Scenario.ScenarioVillage sv = new Scenario.ScenarioVillage();
			sv.key = "village-" + v.id;
			sv.bindVillage = v.id;
			sv.name = v.name;
			sv.culture = v.cultureId.toString();
			sv.founded = v.founded != null ? date(v.founded) : null;
			sv.past.addAll(v.past);
			sv.chronicle.addAll(v.chronicle);
			v.populationHistory.forEach((year, n) -> sv.population.put(String.valueOf(year), n));
			sv.society = v.society != null ? v.society.copy() : null;
			sv.economy = v.economy != null ? akru.villagers.village.economy.Economy.fromJson(v.economy.toJson()) : null;
			sv.heraldry = v.heraldry;
			sv.project = v.project;
			for (VillagerProfile p : data.profiles()) {
				boolean belongs = p.villageId == v.id || (p.villageId < 0 && p.birthVillageId == v.id);
				if (belongs) {
					sv.people.add(person(p));
				}
			}
			s.villages.add(sv);
		}
		java.util.Set<Integer> included = new java.util.HashSet<>();
		s.villages.forEach(sv -> included.add(sv.bindVillage));
		s.world = akru.villagers.world.WorldSection.export(data.world, id -> included.contains(id) ? "village-" + id : null,
				akru.villagers.village.VillageLife.dayIndex(data.calendar.now()), onlyVillage == null).toJson();
		return s;
	}

	public static Scenario.Person person(VillagerProfile p) {
		Scenario.Person out = new Scenario.Person();
		out.key = p.profileId.toString();
		out.profile = p.profileId.toString();
		out.given = p.givenName;
		out.family = p.familyName;
		out.nickname = p.nickname;
		out.status = switch (p.status) {
			case ALIVE -> "alive";
			case MOVED_AWAY -> "moved_away";
			default -> "dead";
		};
		out.born = date(p.birth);
		if (p.death != null) {
			out.died = date(p.death);
		}
		out.deathCause = p.deathCause;
		out.profession = p.profession;
		out.specialisation = p.specialisation;
		out.faith = p.faith;
		for (UUID parent : p.parents) {
			out.parents.add(parent.toString());
		}
		out.past.addAll(p.past);
		out.history.addAll(p.history);
		if (!p.hasMind()) {
			return out;
		}
		out.traits = p.traits.stream().map(Trait::id).toList();
		out.personality = new LinkedHashMap<>();
		for (Axis a : Axis.values()) {
			out.personality.put(a.name().toLowerCase(), p.personality.get(a));
		}
		Map<String, Float> skills = new LinkedHashMap<>();
		for (Skill s : Skill.values()) {
			if (p.skills.get(s) > 0) {
				skills.put(s.id(), p.skills.get(s));
			}
		}
		out.skills = skills;
		out.goals = p.goals.active().stream().map(Enum::name).toList();
		out.achievedGoals = p.goals.achieved().stream().map(LifeGoal::name).toList();
		for (Map.Entry<UUID, Relationship> e : p.relationships.all().entrySet()) {
			Relationship r = e.getValue();
			Scenario.Relation rel = new Scenario.Relation();
			rel.to = e.getKey().toString();
			rel.name = r.name;
			rel.affinity = r.affinity;
			rel.trust = r.trust;
			rel.familiarity = r.familiarity;
			for (RelationTag t : r.tags) {
				rel.tags.add(t.name().toLowerCase());
			}
			if (r.tags.contains(RelationTag.PARTNER)) {
				out.partner = e.getKey().toString();
			}
			out.relationships.add(rel);
		}
		for (Memory m : p.memories.all()) {
			Scenario.MemoryEntry me = new Scenario.MemoryEntry();
			me.type = m.type.name();
			me.about = m.subject != null ? m.subject.toString() : null;
			me.date = date(m.when);
			me.text = m.text;
			me.weight = m.weight;
			out.memories.add(me);
		}
		for (Fact f : p.knowledge.all()) {
			Scenario.FactEntry fe = new Scenario.FactEntry();
			fe.kind = f.kind().name();
			fe.key = f.key();
			fe.text = f.text();
			fe.date = date(f.learned());
			fe.heardFrom = f.heardFrom();
			out.knowledge.add(fe);
		}
		return out;
	}

	static String date(CalendarInstant i) {
		if (i == null) {
			return null;
		}
		return i.toDate(VillagersConfig.get().startingYear).format();
	}
}
