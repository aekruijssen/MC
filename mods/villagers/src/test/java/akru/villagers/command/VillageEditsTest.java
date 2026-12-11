package akru.villagers.command;

import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Project;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Customs;
import akru.villagers.village.society.Governance;
import akru.villagers.world.Edge;
import akru.villagers.world.Relation;
import akru.villagers.world.WorldState;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class VillageEditsTest {
	@Test
	void storesCanBeSetRaisedAndLoweredButNeverBelowNothing() {
		Economy e = new Economy();
		assertEquals("Grain: 0 → 50.", VillageEdits.stock(e, Good.GRAIN, VillageEdits.Op.SET, 50));
		VillageEdits.stock(e, Good.GRAIN, VillageEdits.Op.ADD, 25);
		assertEquals(75, e.stock(Good.GRAIN), 1e-9);
		VillageEdits.stock(e, Good.GRAIN, VillageEdits.Op.TAKE, 500);
		assertEquals(0, e.stock(Good.GRAIN), 1e-9);
		VillageEdits.stockAll(e, VillageEdits.Op.SET, 10);
		for (Good g : Good.values()) {
			assertEquals(10, e.stock(g), 1e-9, g.name());
		}
		VillageEdits.treasury(e, VillageEdits.Op.SET, 40);
		VillageEdits.treasury(e, VillageEdits.Op.TAKE, 15.5);
		assertEquals(24.5, e.treasury, 1e-9);
		assertTrue(VillageEdits.stores(e).get(0).contains("24.5 emeralds"));
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.stock(null, Good.GRAIN, VillageEdits.Op.SET, 1), "no economy yet");
	}

	@Test
	void foodCanBeSetInDaysKeepingItsMix() {
		Economy e = new Economy();
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.foodDays(e, 10), "need unknown until the village has eaten");
		e.demand.put(Good.GRAIN, 3.0);
		e.demand.put(Good.FISH, 1.0);
		e.add(Good.GRAIN, 30);
		e.add(Good.FISH, 10);
		VillageEdits.foodDays(e, 20);
		assertEquals(20, e.foodDays(), 1e-6);
		assertEquals(3, e.stock(Good.GRAIN) / e.stock(Good.FISH), 1e-6, "the same mix as before");
		VillageEdits.foodDays(e, 0);
		assertEquals(0, e.food(), 1e-9, "a famine on demand");
		VillageEdits.foodDays(e, 5);
		assertEquals(5, e.foodDays(), 1e-6, "from empty stores it's shared evenly");
	}

	@Test
	void policiesAndValuesAreSetWithinTheirRange() {
		Governance g = new Governance();
		VillageEdits.policy(g, Governance.Policy.DEFENCE, 90);
		assertEquals(90, g.policy(Governance.Policy.DEFENCE), 1e-6);
		Customs c = new Customs();
		VillageEdits.value(c, CultureValue.MARTIAL, 0.8f);
		assertEquals(0.8f, c.value(CultureValue.MARTIAL), 1e-6);
		VillageEdits.value(c, CultureValue.MARTIAL, 3f);
		assertEquals(1f, c.value(CultureValue.MARTIAL), 1e-6);
	}

	@Test
	void projectsCanBeStartedFinishedAndCancelled() {
		AtomicReference<Project> p = new AtomicReference<>();
		VillageEdits.startProject(null, BuildingKind.DOCK, "1Sp1", p::set);
		assertEquals(BuildingKind.DOCK, p.get().kind);
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.startProject(p.get(), BuildingKind.HOUSE, "1Sp1", x -> {
		}), "one at a time");
		Economy e = new Economy();
		e.add(Good.WOOD, 100);
		e.treasury = 10;
		p.get().day(e, 4, 50);
		double woodLeft = e.stock(Good.WOOD);
		VillageEdits.cancelProject(p.get(), e, () -> p.set(null));
		assertNull(p.get());
		assertEquals(100, e.stock(Good.WOOD), 1e-6, "cancelling gives back what was gathered (had " + woodLeft + ")");
		assertEquals(10, e.treasury, 1e-6);
		Project house = Project.of(BuildingKind.HOUSE, "x", "1Sp1");
		VillageEdits.finishProject(house);
		assertTrue(house.ready());
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.finishProject(null));
	}

	@Test
	void relationsCanBeSet() {
		WorldState w = new WorldState();
		VillageEdits.opinion(w, 2, 1, -80, "1Sp1");
		VillageEdits.trust(w, 1, 2, 150, "1Sp1");
		Relation r = w.relation(1, 2);
		assertEquals(-80, r.opinion, 1e-6);
		assertEquals(100, r.trust, 1e-6, "trust tops out at 100");
		VillageEdits.status(w, 1, 2, Relation.Status.SKIRMISHES, "1Sp2");
		assertEquals(Relation.Status.SKIRMISHES, r.status);
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.status(w, 1, 2, Relation.Status.WAR, "1Sp2"), "war has its own command");
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.treaty(w, 1, 2, Relation.Treaty.TRADE, true, "1Sp2"), "no treaties while raiding");
		VillageEdits.status(w, 1, 2, Relation.Status.PEACE, "1Sp3");
		assertTrue(VillageEdits.treaty(w, 1, 2, Relation.Treaty.ALLIANCE, true, "1Sp3").contains("agreed"));
		assertTrue(VillageEdits.treaty(w, 1, 2, Relation.Treaty.ALLIANCE, true, "1Sp3").contains("already"));
		assertTrue(r.has(Relation.Treaty.ALLIANCE));
		VillageEdits.treaty(w, 1, 2, Relation.Treaty.ALLIANCE, false, "1Sp3");
		assertFalse(r.has(Relation.Treaty.ALLIANCE));
		r.truceUntil = 500;
		VillageEdits.endTruce(w, 1, 2);
		assertEquals(-1, r.truceUntil);
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.endTruce(w, 1, 2));
		assertTrue(VillageEdits.describe(w, 1, 2).stream().anyMatch(l -> l.contains("opinion -80")));
	}

	@Test
	void villagesCanBeToldTheWay() {
		WorldState w = new WorldState();
		assertThrows(IllegalArgumentException.class, () -> VillageEdits.know(w, 1, 2, "1Sp1"), "no way on the map");
		Edge e = new Edge();
		e.a = 1;
		e.b = 2;
		e.distance = 900;
		e.route = "overland";
		e.passable = true;
		w.edges.add(e);
		w.reindex();
		VillageEdits.know(w, 1, 2, "1Sp1");
		assertTrue(e.known);
		assertTrue(VillageEdits.know(w, 2, 1, "1Sp1").contains("already"));
	}

	@Test
	void numbersReadCleanly() {
		assertEquals("0", VillageEdits.n(0.04), "a few hundredths show as nothing, not 0.0");
		assertEquals("0", VillageEdits.n(-0.01));
		assertEquals("12", VillageEdits.n(12));
		assertEquals("12.5", VillageEdits.n(12.5));
		assertEquals("-80", VillageEdits.n(-80));
	}

	@Test
	void enumNamesAreReadInAnyCase() {
		assertEquals(Good.GRAIN, EditCommand.parse(Good.class, "grain"));
		assertEquals(Relation.Treaty.NON_AGGRESSION, EditCommand.parse(Relation.Treaty.class, "Non_Aggression"));
		var ex = assertThrows(IllegalArgumentException.class, () -> EditCommand.parse(Good.class, "gold"));
		assertTrue(ex.getMessage().contains("grain"), "lists what's allowed: " + ex.getMessage());
	}
}
