package akru.villagers.village.build;

import akru.villagers.village.society.Establishment;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlacesTest {
	static Establishment place(String key, Establishment.Kind kind) {
		Establishment e = new Establishment();
		e.key = key;
		e.name = key;
		e.kind = kind;
		return e;
	}

	static Building building(BuildingKind kind, String establishment) {
		Building b = new Building();
		b.kind = kind;
		b.establishment = establishment;
		return b;
	}

	@Test
	void everyPlaceButTheBurialGroundHasABuilding() {
		for (Establishment.Kind k : Establishment.Kind.values()) {
			if (k == Establishment.Kind.CEMETERY) {
				assertNull(Places.kindFor(k));
			} else {
				assertNotNull(Places.kindFor(k), k.name());
				assertTrue(Places.PRIORITY.contains(k), k + " has its turn");
			}
		}
		for (BuildingKind b : BuildingKind.values()) {
			Establishment.Kind k = Places.placeFor(b);
			if (k != null) {
				assertEquals(b, Places.kindFor(k), "a " + b + " founds a place that lives in it");
			}
		}
	}

	@Test
	void unhousedPlacesComeInOrderAndOldBuildingsCount() {
		List<Establishment> places = new ArrayList<>(List.of(place("school", Establishment.Kind.SCHOOL), place("goose", Establishment.Kind.TAVERN),
				place("well", Establishment.Kind.WELL), place("granary", Establishment.Kind.GRANARY), place("dead", Establishment.Kind.CEMETERY),
				place("jetty", Establishment.Kind.DOCK)));
		Establishment shut = place("old-inn", Establishment.Kind.TAVERN);
		shut.status = Establishment.Status.CLOSED;
		places.add(shut);
		List<Building> built = new ArrayList<>();
		// a storehouse from before buildings knew their place houses the granary
		built.add(building(BuildingKind.STOREHOUSE, null));
		assertEquals(List.of("well", "goose", "school"), Places.unhoused(places, built, false).stream().map(e -> e.key).toList());
		assertEquals(List.of("well", "goose", "school", "jetty"), Places.unhoused(places, built, true).stream().map(e -> e.key).toList());
		built.add(building(BuildingKind.TAVERN, "goose"));
		assertEquals(List.of("well", "school"), Places.unhoused(places, built, false).stream().map(e -> e.key).toList());
		assertSame(built.get(1), Places.of(places.get(1), built));
		assertSame(built.get(0), Places.of(places.get(3), built), "the old storehouse");
		assertNull(Places.of(places.get(0), built));
	}

	@Test
	void newPlacesAreNamedForTheVillage() {
		assertEquals("The Ashmoor Arms", Places.name(BuildingKind.TAVERN, "Ashmoor"));
		assertEquals("Ashmoor School", Places.name(BuildingKind.SCHOOL, "Ashmoor"));
		for (BuildingKind b : BuildingKind.values()) {
			if (Places.placeFor(b) != null) {
				assertFalse(Places.description(b).isBlank());
			}
		}
	}

	@Test
	void signsWrapNamesNeatly() {
		assertEquals(List.of("", "The Drunken", "Goose"), Signs.wrap("The Drunken Goose"));
		assertEquals(List.of("", "Well"), Signs.wrap("Well"));
		List<String> long_ = Signs.wrap("The Very Long Named Hall of the Worshipful Company of Wheelwrights");
		assertEquals(Signs.LINES, long_.size());
		long_.forEach(l -> assertTrue(l.length() <= Signs.WIDTH, l));
		assertEquals(List.of("", "Aaaaaaaaaaaaaaa", "aaa"), Signs.wrap("Aaaaaaaaaaaaaaaaaa"));
		assertEquals("\nThe Drunken\nGoose", Signs.text("The Drunken Goose"));
	}

	@Test
	void establishmentBuildingsHaveTheirWorkstationsAndANameOverTheDoor() {
		Map<BuildingKind, List<Part>> wants = Map.of(
				BuildingKind.TAVERN, List.of(Part.SMOKER, Part.BARREL, Part.SEAT, Part.TABLE),
				BuildingKind.SCHOOL, List.of(Part.LECTERN, Part.BOOKSHELF, Part.SEAT),
				BuildingKind.LIBRARY, List.of(Part.LECTERN, Part.BOOKSHELF),
				BuildingKind.SHRINE, List.of(Part.BREWING, Part.CANDLE),
				BuildingKind.HEALER, List.of(Part.BREWING, Part.CAULDRON, Part.BED_HEAD),
				BuildingKind.WORKSHOP, List.of(Part.SMITHING, Part.GRINDSTONE, Part.BLAST_FURNACE, Part.STONECUTTER, Part.ANVIL),
				BuildingKind.STOREHOUSE, List.of(Part.BARREL, Part.COMPOSTER),
				BuildingKind.TOWN_HALL, List.of(Part.LECTERN, Part.CARTOGRAPHY),
				BuildingKind.WELL, List.of(Part.WATER));
		for (var e : wants.entrySet()) {
			Blueprint b = Blueprint.of(e.getKey());
			for (Part p : e.getValue()) {
				assertTrue(b.blocks.stream().anyMatch(x -> x.part() == p), e.getKey() + " has a " + p);
			}
		}
		for (BuildingKind k : BuildingKind.values()) {
			long signs = Blueprint.of(k).blocks.stream().filter(x -> x.part() == Part.NAME_SIGN).count();
			boolean named = Places.placeFor(k) != null && k != BuildingKind.DOCK;
			assertEquals(named ? 1 : 0, signs, k + " name signs");
		}
		Blueprint house = Blueprint.of(BuildingKind.TAVERN);
		var sign = house.blocks.stream().filter(x -> x.part() == Part.NAME_SIGN).findFirst().orElseThrow();
		assertEquals(BuildingKind.TAVERN.depth(), sign.z(), "on the front, outside");
		assertTrue(house.blocks.stream().anyMatch(x -> x.x() == sign.x() && x.y() == sign.y() && x.z() == sign.z() - 1
				&& (x.part() == Part.WALL || x.part() == Part.BEAM)), "hung on solid wall");
	}

	@Test
	void theWayInIsLeftClear() {
		for (BuildingKind k : List.of(BuildingKind.TAVERN, BuildingKind.SCHOOL, BuildingKind.LIBRARY, BuildingKind.SHRINE, BuildingKind.HEALER,
				BuildingKind.WORKSHOP, BuildingKind.TOWN_HALL, BuildingKind.STOREHOUSE)) {
			Blueprint b = Blueprint.of(k);
			int door = k.width() / 2;
			for (int z = k.depth() - 2; z >= k.depth() - 3; z--) {
				int zz = z;
				assertTrue(b.blocks.stream().noneMatch(x -> x.x() == door && x.z() == zz && (x.y() == 1 || x.y() == 2) && x.part() != Part.AIR),
						k + " inside the door at z " + z);
			}
		}
	}

	@Test
	void establishmentProjectsCostSomething() {
		for (BuildingKind k : List.of(BuildingKind.WELL, BuildingKind.TAVERN, BuildingKind.SCHOOL, BuildingKind.SHRINE, BuildingKind.HEALER,
				BuildingKind.WORKSHOP, BuildingKind.LIBRARY)) {
			Project p = Project.of(k, "why", "1.1.1");
			assertTrue(p.workNeeded > 0 && !p.needs.isEmpty(), k.name());
		}
		assertTrue(Project.of(BuildingKind.TAVERN, "", "").workNeeded > Project.of(BuildingKind.WELL, "", "").workNeeded);
	}
}
