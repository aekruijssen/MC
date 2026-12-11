package akru.villagers.villager;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.social.RelationTag;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FamilyTreeTest {
	private final Map<UUID, VillagerProfile> all = new HashMap<>();

	private VillagerProfile person(String given, String family, int bornSeason, VillagerProfile... parents) {
		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), UUID.randomUUID());
		p.givenName = given;
		p.familyName = family;
		p.birth = new CalendarInstant(bornSeason, 1, 30);
		for (VillagerProfile parent : parents) {
			p.parents.add(parent.profileId);
		}
		all.put(p.profileId, p);
		return p;
	}

	@Test
	void ancestorsDescendantsAndSiblings() {
		VillagerProfile gp1 = person("Old", "Thatcher", 0);
		VillagerProfile gp2 = person("Elder", "Miller", 1);
		VillagerProfile mum = person("Mira", "Thatcher", 10, gp1, gp2);
		VillagerProfile dad = person("Dain", "Cooper", 11);
		VillagerProfile me = person("Ada", "Thatcher", 20, mum, dad);
		VillagerProfile sister = person("Bea", "Thatcher", 22, mum, dad);
		VillagerProfile halfBrother = person("Cal", "Thatcher", 23, mum);
		VillagerProfile kid = person("Finn", "Thatcher", 30, me);
		VillagerProfile grandkid = person("Gus", "Thatcher", 40, kid);

		var ancestors = FamilyTree.ancestors(me, all::get, 4);
		assertEquals(List.of(mum, gp1, gp2, dad), ancestors.stream().map(FamilyTree.Entry::person).toList());
		assertEquals("Grandparent", ancestors.get(1).relation());
		assertEquals(2, ancestors.get(1).depth());

		var index = FamilyTree.childrenIndex(all.values());
		var sibs = FamilyTree.siblings(me, index);
		assertEquals(2, sibs.size());
		assertEquals("Sibling", sibs.stream().filter(e -> e.person() == sister).findFirst().orElseThrow().relation());
		assertEquals("Half-sibling", sibs.stream().filter(e -> e.person() == halfBrother).findFirst().orElseThrow().relation());

		var desc = FamilyTree.descendants(me, index, 3);
		assertEquals(List.of(kid, grandkid), desc.stream().map(FamilyTree.Entry::person).toList());
		assertEquals("Grandchild", desc.get(1).relation());
		assertEquals("Great-great-grandparent", FamilyTree.ancestorName(4));
	}

	@Test
	void familiesAndGenerations() {
		VillagerProfile a = person("A", "Thatcher", 0);
		VillagerProfile b = person("B", "Thatcher", 10, a);
		person("C", "Thatcher", 20, b);
		person("D", "Miller", 5);
		var families = FamilyTree.byFamily(all.values());
		assertEquals("Thatcher", families.keySet().iterator().next(), "largest family first");
		assertEquals(3, FamilyTree.generations(families.get("Thatcher")));
		assertEquals(1, FamilyTree.generations(families.get("Miller")));
	}

	@Test
	void partnerComesFromTheRelationship() {
		VillagerProfile a = person("A", "X", 0);
		VillagerProfile b = person("B", "Y", 0);
		a.personality = new akru.villagers.villager.personality.Personality();
		a.relationships.getOrCreate(b.profileId, "B").tags.add(RelationTag.PARTNER);
		assertSame(b, FamilyTree.partner(a, all::get));
		assertNull(FamilyTree.partner(b, all::get));
	}
}
