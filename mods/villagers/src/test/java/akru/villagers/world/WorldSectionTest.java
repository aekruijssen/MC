package akru.villagers.world;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WorldSectionTest {
	static WorldState world() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(2, 300, 0, false));
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(3, 1500, 0, false));
		return w;
	}

	@Test
	void relationsWarsAndVassalsGoThroughAStateFile() {
		WorldState w = world();
		Relation r = w.relationOrNew(1, 2, "10Sp1");
		r.opinion = -70;
		r.trust = 12;
		r.remember("11Su3", "Grimhold burned our barns", -0.6f);
		r.raids = 4;
		r.status = Relation.Status.WAR;
		r.war = new Relation.War();
		r.war.attacker = 1;
		r.war.cause = "years of raiding";
		r.war.started = "12Sp1";
		r.war.score = 35;
		r.war.battles = 3;
		Relation s = w.relationOrNew(1, 3, "10Sp1");
		s.overlord = 1;
		s.truceUntil = 500;
		s.treaties.add(Relation.Treaty.NON_AGGRESSION);
		Regions.update(w, Map.of(1, new Site(1, "Grimhold"), 2, new Site(2, "Meadowby"), 3, new Site(3, "Farfield")), "10Sp1");
		w.addChronicle("12Sp1  Grimhold made war on Meadowby (years of raiding).");

		WorldSection out = WorldSection.export(w, id -> "v" + id, 400, true);
		String json = out.toJson().toString();
		WorldSection back = WorldSection.fromJson(JsonParser.parseString(json));

		// load it into a new world where the villages have other ids (11, 12, 13)
		WorldState fresh = new WorldState();
		WorldFixtures.add(fresh, WorldFixtures.FLAT, WorldFixtures.node(11, 0, 0, false));
		WorldFixtures.add(fresh, WorldFixtures.FLAT, WorldFixtures.node(12, 300, 0, false));
		WorldFixtures.add(fresh, WorldFixtures.FLAT, WorldFixtures.node(13, 1500, 0, false));
		assertFalse(fresh.known(11, 13));
		var notes = back.apply(fresh, k -> Integer.parseInt(k.substring(1)) + 10, 1000);
		assertTrue(notes.isEmpty(), notes.toString());
		Relation war = fresh.relation(11, 12);
		assertEquals(Relation.Status.WAR, war.status);
		assertEquals(-70, war.opinion, 1e-6);
		assertEquals(11, war.war.attacker);
		assertEquals("years of raiding", war.war.cause);
		assertEquals(3, war.war.battles);
		assertEquals(4, war.raids);
		assertEquals("Grimhold burned our barns", war.memories.get(0).text);
		Relation lord = fresh.relation(11, 13);
		assertEquals(11, lord.overlord);
		assertEquals(13, lord.vassal());
		assertEquals(1100, lord.truceUntil, "100 days of truce were left");
		assertTrue(lord.has(Relation.Treaty.NON_AGGRESSION));
		assertTrue(fresh.known(11, 13), "villages with dealings know each other");
		assertTrue(fresh.chronicle.stream().anyMatch(l -> l.contains("made war on")));
		Regions.update(fresh, Map.of(11, new Site(11, "Someplace"), 12, new Site(12, "Other"), 13, new Site(13, "Far")), "20Sp1");
		assertEquals(w.regionOf(1).name, fresh.regionOf(11).name, "region names come from the file");
	}

	@Test
	void unknownVillagesAndOddValuesAreSkippedSafely() {
		WorldState w = world();
		String json = """
				{"relations": [
				  {"a": "v1", "b": "nowhere", "status": "PEACE"},
				  {"a": "v1", "b": "v2", "status": "BLOOD_FEUD", "opinion": 500, "treaties": ["TRADE", "SECRET"], "overlord": "v3"},
				  {"a": "v2", "b": "v3", "status": "WAR"}
				]}""";
		var notes = WorldSection.fromJson(JsonParser.parseString(json)).apply(w, k -> k.equals("nowhere") ? null : Integer.parseInt(k.substring(1)), 0);
		assertEquals(1, notes.size());
		Relation r = w.relation(1, 2);
		assertEquals(Relation.Status.PEACE, r.status, "unknown status falls back");
		assertEquals(100, r.opinion, 1e-6);
		assertEquals(1, r.treaties.size());
		assertNull(r.overlord, "an overlord must be one of the pair");
		assertEquals(Relation.Status.SKIRMISHES, w.relation(2, 3).status, "a war without an attacker becomes raiding");
		assertNotNull(WorldSection.fromJson(null));
	}
}
