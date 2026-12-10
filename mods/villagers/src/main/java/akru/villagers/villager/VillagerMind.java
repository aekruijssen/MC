package akru.villagers.villager;

import akru.villagers.content.Culture;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.core.WorldData;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.personality.TraitGenerator;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.skills.Skills;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Creates a villager's mind (personality, traits, skills, goals, family ties). */
public final class VillagerMind {
	private VillagerMind() {
	}

	/**
	 * @param parents parent profiles (empty for villagers that existed before tracking)
	 */
	public static void initialize(VillagerProfile p, Culture culture, List<VillagerProfile> parents, Random random,
			int vanillaLevel, CalendarInstant now) {
		List<Set<Trait>> parentTraits = new ArrayList<>();
		List<VillagerProfile> withMinds = parents.stream().filter(VillagerProfile::hasMind).toList();
		if (withMinds.isEmpty()) {
			p.personality = Personality.random(random);
		} else {
			p.personality = Personality.inherit(withMinds.get(0).personality, withMinds.size() > 1 ? withMinds.get(1).personality : null, random);
			for (VillagerProfile parent : withMinds) {
				parentTraits.add(parent.traits);
			}
		}
		p.traits.clear();
		p.traits.addAll(TraitGenerator.generate(random, p.personality, culture.traitBias(), parentTraits));

		LifeStage stage = p.lifeStage(now).stage();
		Skill primary = ProfessionSkills.forProfession(p.profession);
		p.skills = p.bornObserved ? new Skills() : Skills.initial(primary, stage, vanillaLevel, random);
		if (stage.ordinal() >= LifeStage.TEENAGER.ordinal()) {
			p.goals = Goals.choose(p.traits, p.personality, random);
		}
		p.lastSlowUpdate = now;
	}

	/** Family ties for a newborn: parents, partner between the parents, siblings. */
	public static void linkFamily(VillagerProfile child, List<VillagerProfile> parents, WorldData data, CalendarInstant now) {
		for (VillagerProfile parent : parents) {
			Relationship toParent = child.relationships.getOrCreate(parent.profileId, parent.displayName());
			toParent.tags.add(RelationTag.PARENT);
			toParent.affinity = 60;
			toParent.familiarity = 40;
			Relationship toChild = parent.relationships.getOrCreate(child.profileId, child.displayName());
			toChild.tags.add(RelationTag.CHILD);
			toChild.affinity = 70;
			toChild.familiarity = 40;
			parent.memories.add(Memories.of(MemoryType.BORN_CHILD, child.profileId, child.displayName(), now,
					child.displayName() + " was born"));
		}
		if (parents.size() == 2) {
			VillagerProfile a = parents.get(0);
			VillagerProfile b = parents.get(1);
			Relationship ab = a.relationships.getOrCreate(b.profileId, b.displayName());
			Relationship ba = b.relationships.getOrCreate(a.profileId, a.displayName());
			ab.tags.add(RelationTag.PARTNER);
			ba.tags.add(RelationTag.PARTNER);
			ab.addAffinity(10);
			ba.addAffinity(10);
		}
		for (VillagerProfile other : data.profiles()) {
			if (other == child || !other.isAlive()) {
				continue;
			}
			boolean sibling = other.parents.stream().anyMatch(child.parents::contains);
			if (sibling) {
				Relationship cs = child.relationships.getOrCreate(other.profileId, other.displayName());
				cs.tags.add(RelationTag.SIBLING);
				cs.affinity = Math.max(cs.affinity, 40);
				Relationship sc = other.relationships.getOrCreate(child.profileId, child.displayName());
				sc.tags.add(RelationTag.SIBLING);
				sc.affinity = Math.max(sc.affinity, 40);
			}
		}
	}
}
