package akru.villagers.village.society;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PostsTest {
	private static Establishment place(Society s, String name, Establishment.Kind kind, Ref keeper) {
		Establishment e = new Establishment();
		e.key = name.toLowerCase();
		e.name = name;
		e.kind = kind;
		e.keeper = keeper;
		s.establishments.add(e);
		return e;
	}

	@Test
	void everyPostCountsAgainstItsHolder() {
		Society s = new Society();
		Ref ada = new Ref("a", "Ada");
		place(s, "Mill", Establishment.Kind.MILL, ada);
		place(s, "Tavern", Establishment.Kind.TAVERN, ada);
		s.governance.leader = ada;
		s.governance.council.add(ada);
		assertEquals(3.5, Posts.load(s, "a"));
		assertEquals(0, Posts.load(s, "b"));
		Establishment shut = place(s, "Old Mill", Establishment.Kind.MILL, ada);
		shut.status = Establishment.Status.CLOSED;
		assertEquals(3.5, Posts.load(s, "a"), "a closed place is no post");
	}

	@Test
	void oneWhoKeepsSixPlacesHandsThemToThoseWithNone() {
		Society s = new Society();
		Ref ada = new Ref("a", "Ada");
		for (String n : List.of("Mill", "Tavern", "Market", "Library", "Granary", "Bakery")) {
			place(s, n, Establishment.Kind.TAVERN, ada);
		}
		List<Ref> people = List.of(ada, new Ref("b", "Bo"), new Ref("c", "Cy"), new Ref("d", "Di"));
		assertEquals(1, Posts.spread(s, people, 1).size(), "gradually: one at a time");
		var rest = Posts.spread(s, people, 10);
		assertEquals(2, rest.size(), "until no one's left with nothing to do");
		for (String id : List.of("b", "c", "d")) {
			assertEquals(1, Posts.load(s, id), id + " keeps one place");
		}
		assertEquals(3, Posts.load(s, "a"), "and the busiest keeps the rest");
		assertTrue(Posts.spread(s, people, 10).isEmpty(), "with no one free, nothing changes");
	}

	@Test
	void placesThatGoWithAnotherPostStayWithIt() {
		Society s = new Society();
		Ref priest = new Ref("p", "Pia");
		Faith f = new Faith();
		f.key = "sun";
		f.name = "the Sun";
		f.head = priest;
		s.faiths.add(f);
		Establishment temple = place(s, "Temple", Establishment.Kind.TEMPLE, priest);
		temple.faith = "sun";
		place(s, "Library", Establishment.Kind.LIBRARY, priest);
		assertTrue(Posts.bound(s, temple));
		var moved = Posts.spread(s, List.of(priest, new Ref("q", "Quin")), 10);
		assertEquals(1, moved.size());
		assertEquals("Library", moved.get(0).place().name, "the library goes, the temple stays with its priest");
		assertTrue(temple.keeper.is("p"));
	}
}
