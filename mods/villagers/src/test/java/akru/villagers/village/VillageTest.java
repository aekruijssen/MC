package akru.villagers.village;

import akru.villagers.core.calendar.CalendarInstant;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VillageTest {
	static Village sample(int id, BlockPos center) {
		Village v = new Village(id);
		v.name = "Oakbury";
		v.cultureId = new Identifier("villagers", "plains");
		v.dimension = "minecraft:overworld";
		v.center = center;
		v.bells.add(center);
		v.origin = VillageOrigin.VANILLA;
		v.structureId = "minecraft:village_plains";
		v.recordedOn = new CalendarInstant(0, 1, 30);
		v.members.add(UUID.randomUUID());
		v.addChronicle("10Sp1  Oakbury was first recorded.");
		return v;
	}

	@Test
	void roundTripsThroughNbt() {
		Village v = sample(4, new BlockPos(-407, 72, -747));
		Village w = Village.fromNbt(v.toNbt());
		assertEquals(4, w.id);
		assertEquals("Oakbury", w.name);
		assertEquals(v.cultureId, w.cultureId);
		assertEquals(v.dimension, w.dimension);
		assertEquals(v.center, w.center);
		assertEquals(v.bells, w.bells);
		assertEquals(VillageOrigin.VANILLA, w.origin);
		assertEquals("minecraft:village_plains", w.structureId);
		assertEquals(v.recordedOn, w.recordedOn);
		assertEquals(v.members, w.members);
		assertEquals(v.chronicle, w.chronicle);
	}

	@Test
	void standingAndRequestsSurviveSaving() {
		Village v = sample(3, new BlockPos(0, 64, 0));
		UUID alex = UUID.randomUUID();
		v.players.of(alex.toString(), "Alex").add("4Sp1", 100, "Killed Edda", -45, false);
		v.players.of(alex.toString(), "Alex").add("4Sp2", 101, "Heard that Alex helped Ashby", 5, true);
		akru.villagers.player.Quest q = new akru.villagers.player.Quest();
		q.id = 7;
		q.kind = akru.villagers.player.Quest.Kind.SUPPLY;
		q.good = akru.villagers.village.economy.Good.GRAIN;
		q.count = 40;
		q.done = 12;
		q.reward = 5;
		q.helpers.put(alex.toString(), 12);
		v.players.quests.add(q);
		v.players.nextQuest = 8;
		Village w = Village.fromNbt(v.toNbt());
		var s = w.players.standing.get(alex.toString());
		assertEquals("Alex", s.name);
		assertEquals(2, s.deeds.size());
		assertTrue(s.deeds.get(1).heard);
		assertEquals(-40, s.score(101), 1, "the same score back");
		var back = w.players.quests.get(0);
		assertEquals(akru.villagers.village.economy.Good.GRAIN, back.good);
		assertEquals(12, back.done);
		assertEquals(12, back.helpers.get(alex.toString()));
		assertEquals(8, w.players.nextQuest);
		assertTrue(Village.fromNbt(sample(4, BlockPos.ORIGIN).toNbt()).players.standing.isEmpty(), "nothing saved when there's nothing");
	}

	@Test
	void citizensBallotsAndOfficeSurviveSaving() {
		Village v = sample(3, new BlockPos(0, 64, 0));
		UUID alex = UUID.randomUUID();
		v.players.of(alex.toString(), "Alex").seen(40);
		v.players.citizens.put(alex.toString(), new akru.villagers.player.VillagePlayers.Citizen("Alex", "3Sp1"));
		v.players.citizens.get(alex.toString()).stands = true;
		akru.villagers.player.Ballot b = new akru.villagers.player.Ballot();
		b.date = "1Su1";
		b.day = 90;
		b.candidates.add(new akru.villagers.player.Ballot.Candidate("player:" + alex, "Alex", true, 1.5));
		b.votes.put(alex.toString(), "player:" + alex);
		v.players.ballot = b;
		v.players.office.changed.put("taxes", 7L);
		v.players.office.lawSeason = 7;
		Village w = Village.fromNbt(v.toNbt());
		assertEquals(1, w.players.standing.get(alex.toString()).days);
		assertEquals(40, w.players.standing.get(alex.toString()).lastDay);
		assertTrue(w.players.citizens.get(alex.toString()).stands);
		assertEquals("3Sp1", w.players.citizens.get(alex.toString()).since);
		assertEquals("Alex", w.players.ballot.candidates.get(0).name);
		assertTrue(w.players.ballot.candidates.get(0).player);
		assertEquals("player:" + alex, w.players.ballot.votes.get(alex.toString()));
		assertEquals(7L, w.players.office.changed.get("taxes"));
		assertEquals(7, w.players.office.lawSeason);
	}

	@Test
	void disastersSurviveSaving() {
		Village v = sample(2, BlockPos.ORIGIN);
		v.disasters.add(new akru.villagers.village.disaster.Disaster(akru.villagers.village.disaster.Disaster.Kind.DROUGHT, "3Su4", 120, 22, 0.8f));
		Village w = Village.fromNbt(v.toNbt());
		assertEquals(1, w.disasters.size());
		var d = w.disasters.get(0);
		assertEquals(akru.villagers.village.disaster.Disaster.Kind.DROUGHT, d.kind);
		assertEquals(22, d.days);
		assertEquals(120, d.startDay);
		assertEquals(0.8f, d.severity, 1e-6);
		assertTrue(Village.fromNbt(sample(2, BlockPos.ORIGIN).toNbt()).disasters.isEmpty());
	}

	@Test
	void justiceSurvivesSaving() {
		Village v = sample(2, BlockPos.ORIGIN);
		var s = akru.villagers.village.justice.Justice.sentence(akru.villagers.village.justice.Justice.Offence.MURDER, 0,
				akru.villagers.village.society.GovernmentType.ELECTED_MAYOR, akru.villagers.village.society.Laws.NONE, false);
		v.justice.sentence("p1", "Alex", s, "2Sp3", 40, "Murder");
		v.justice.convictions.put("someone", 2);
		v.justice.addCase("2Sp3  Alex: murder.");
		Village w = Village.fromNbt(v.toNbt());
		assertTrue(w.justice.outlaw("p1"));
		assertEquals(s.fine(), w.justice.of("p1").owed);
		assertEquals(2, w.justice.convictions.get("someone"));
		assertEquals(1, w.justice.cases.size());
		assertTrue(Village.fromNbt(sample(2, BlockPos.ORIGIN).toNbt()).justice.empty());
	}

	@Test
	void playerBuiltHasNoStructure() {
		Village v = sample(1, BlockPos.ORIGIN);
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.structureId = null;
		Village w = Village.fromNbt(v.toNbt());
		assertEquals(VillageOrigin.PLAYER_BUILT, w.origin);
		assertNull(w.structureId);
	}

	@Test
	void isNearChecksDimensionAndRadius() {
		Village v = sample(1, new BlockPos(0, 64, 0));
		assertTrue(v.isNear("minecraft:overworld", new BlockPos(30, 64, 30), 64));
		assertFalse(v.isNear("minecraft:overworld", new BlockPos(100, 64, 0), 64));
		assertFalse(v.isNear("minecraft:the_nether", new BlockPos(0, 64, 0), 64));
	}

	@Test
	void chronicleIsCapped() {
		Village v = sample(1, BlockPos.ORIGIN);
		for (int i = 0; i < Village.MAX_CHRONICLE + 10; i++) {
			v.addChronicle("entry " + i);
		}
		assertEquals(Village.MAX_CHRONICLE, v.chronicle.size());
	}
}
