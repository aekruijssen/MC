package akru.villagers.village.society;

import akru.villagers.core.calendar.CalendarInstant;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SocietyTest {
	static CalendarInstant day(long season, int day) {
		return new CalendarInstant(season, day, 30);
	}

	static Festival fest(String when, int days) {
		Festival f = new Festival();
		f.name = "Test";
		f.when = when;
		f.days = days;
		return f;
	}

	@Test
	void holidaysComeRoundEachYear() {
		Festival harvest = fest("Fa20", 2);
		CalendarInstant summer = day(4 * 3 + 1, 5); // year 3, Summer 5
		assertEquals(day(4 * 3 + 2, 20), harvest.next(summer));
		assertEquals(30 - 5 + 20, harvest.daysUntil(summer));
		assertTrue(harvest.isOn(day(4 * 3 + 2, 20)));
		assertTrue(harvest.isOn(day(4 * 3 + 2, 21)));
		assertFalse(harvest.isOn(day(4 * 3 + 2, 22)));
		assertEquals(0, harvest.daysUntil(day(4 * 3 + 2, 20)), "today counts");
		assertEquals(day(4 * 4 + 2, 20), harvest.next(day(4 * 3 + 2, 25)), "missed this year: next year");
	}

	@Test
	void aMidwinterFestivalCanRunIntoTheNewYear() {
		Festival f = fest("Wi30", 3);
		assertTrue(f.isOn(day(4 * 5 + 3, 30)));
		assertTrue(f.isOn(day(4 * 6, 1)), "Spring 1 of the next year");
		assertFalse(f.isOn(day(4 * 6, 3)));
	}

	@Test
	void holidayDaysFitShortSeasons() {
		Festival f = fest("Su28", 1);
		CalendarInstant shortSeasons = new CalendarInstant(4, 1, 10);
		assertEquals(10, f.next(shortSeasons).day());
		assertFalse(fest("Midsummer", 1).valid());
	}

	@Test
	void handWrittenFilesAreReadForgivingly() {
		Society s = Society.fromJson("""
				{ "governance": { "type": "Elected Mayor", "leader": { "id": "a", "name": "Ann" } },
				  "organizations": [ { "key": "o", "name": "Smiths", "kind": "GUILD" }, { "key": "p", "name": "?", "kind": "space-pirates" } ],
				  "festivals": [ { "name": "Fair", "kind": "fair", "when": "su10" } ],
				  "establishments": [ { "name": "Inn", "kind": "tavern" } ] }
				""");
		assertEquals(GovernmentType.ELECTED_MAYOR, s.governance.type);
		assertEquals("Mayor", s.governance.title());
		assertEquals(Organization.Kind.GUILD, s.organizations.get(0).kind);
		assertEquals(Organization.Kind.SOCIETY, s.organizations.get(1).kind, "unknown kinds don't break the file");
		assertEquals(Festival.Kind.FAIR, s.festivals.get(0).kind);
		assertTrue(s.festivals.get(0).valid());
		assertEquals(Establishment.Kind.TAVERN, s.establishments.get(0).kind);
		assertEquals(Establishment.Status.OPEN, s.establishments.get(0).status);
		assertNotNull(Society.fromJson("{}").governance.terms, "an empty society is usable");
		assertTrue(Society.fromJson("{}").isEmpty());
	}

	@Test
	void enumsAreWrittenInLowerCase() {
		Society s = new Society();
		s.governance.type = GovernmentType.HEREDITARY_CHIEF;
		assertTrue(s.toJson().contains("\"hereditary_chief\""));
	}

	static Society village() {
		Society s = new Society();
		s.governance.type = GovernmentType.ELECTED_MAYOR;
		Ref ann = new Ref("ann", "Ann");
		s.governance.leader = ann;
		Governance.Term t = new Governance.Term();
		t.person = ann;
		t.title = "Mayor";
		t.from = "20Sp1";
		s.governance.terms.add(t);
		s.governance.council.add(ann);
		s.governance.council.add(new Ref("bo", "Bo"));
		Organization g = new Organization();
		g.key = "g";
		g.name = "Smiths' Guild";
		g.kind = Organization.Kind.GUILD;
		g.leader = ann;
		g.founder = ann;
		g.founded = "21Sp1";
		g.members.addAll(List.of(ann, new Ref("bo", "Bo")));
		s.organizations.add(g);
		Establishment e = new Establishment();
		e.name = "Ann's Forge";
		e.keeper = ann;
		e.founder = ann;
		e.founded = "22Sp1";
		s.establishments.add(e);
		Faith f = new Faith();
		f.key = "f";
		f.name = "The Old Hearth";
		f.head = ann;
		f.clergyTitle = "Hearth-keeper";
		s.faiths.add(f);
		return s;
	}

	@Test
	void rolesAreListed() {
		List<String> roles = village().rolesOf("ann");
		assertTrue(roles.contains("Mayor"), roles.toString());
		assertTrue(roles.contains("Guildmaster of Smiths' Guild"));
		assertTrue(roles.contains("Hearth-keeper of The Old Hearth"));
		assertTrue(roles.contains("Founded Ann's Forge (22Sp1)"));
		assertEquals(List.of("Member of the council", "Member of Smiths' Guild"), village().rolesOf("bo"));
	}

	@Test
	void deathVacatesEveryRole() {
		Society s = village();
		List<String> lines = s.vacate("ann", "30Fa2", "died");
		assertNull(s.governance.leader);
		Governance.Term t = s.governance.terms.get(0);
		assertEquals("30Fa2", t.to);
		assertEquals("died", t.ended);
		assertEquals(1, s.governance.council.size());
		assertEquals("bo", s.organizations.get(0).leader.id, "the next member leads");
		assertNull(s.faiths.get(0).head);
		assertNull(s.establishments.get(0).keeper);
		assertEquals("ann", s.establishments.get(0).founder.id, "founders stay founders");
		assertFalse(lines.isEmpty());
		assertTrue(lines.get(0).contains("Mayor"));
	}

	@Test
	void keysBecomeIds() {
		Society s = village();
		s.remap(Map.of("ann", "uuid-ann", "bo", "uuid-bo")::get);
		assertEquals("uuid-ann", s.governance.leader.id);
		assertTrue(s.refs().stream().allMatch(r -> r.id.startsWith("uuid-")));
	}
}
