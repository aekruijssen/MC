package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Who holds what in a village: places kept, the leadership, a faith's headship, a group's lead. A
 * village shares its posts out: someone who already holds one is the last choice for another while
 * there's anyone who holds none. Some posts go together by nature (a faith's head keeps its
 * temple, the militia's captain the watchtower, a guild's master its hall), and those stay together.
 * Pure.
 */
public final class Posts {
	/** What each post already held counts against someone, when choosing who's to hold another. */
	public static final double PENALTY = 4;

	private Posts() {
	}

	/** How many posts a person holds: places kept, leading the village, a faith or a group (a seat on the council counts half). */
	public static double load(Society s, @Nullable String id) {
		if (id == null) {
			return 0;
		}
		double n = 0;
		for (Establishment e : s.establishments) {
			if (e.open() && e.keeper != null && e.keeper.is(id)) {
				n++;
			}
		}
		Governance g = s.governance;
		if (g.leader != null && g.leader.is(id)) {
			n++;
		}
		for (Ref r : g.council) {
			if (r.is(id)) {
				n += 0.5;
			}
		}
		for (Faith f : s.faiths) {
			if (f.head != null && f.head.is(id)) {
				n++;
			}
		}
		for (Organization o : s.organizations) {
			if (o.active() && o.leader != null && o.leader.is(id)) {
				n++;
			}
		}
		return n;
	}

	/** Whether the place goes with another post its keeper holds (temple and faith, watchtower and militia, hall and guild). */
	public static boolean bound(Society s, Establishment e) {
		if (e.keeper == null) {
			return false;
		}
		return switch (e.kind) {
			case SHRINE, TEMPLE -> {
				Faith f = e.faith == null ? null : s.faith(e.faith);
				yield f != null && f.head != null && f.head.is(e.keeper.id);
			}
			case WATCHTOWER -> s.organizations.stream().anyMatch(o -> o.active() && o.kind == Organization.Kind.MILITIA && o.leader != null
					&& o.leader.is(e.keeper.id));
			case GUILD_HALL -> {
				Organization o = e.organization == null ? null : s.organization(e.organization);
				yield o != null && o.leader != null && o.leader.is(e.keeper.id);
			}
			default -> false;
		};
	}

	/** A place handed from one keeper to another. */
	public record Handover(Establishment place, Ref from, Ref to) {
	}

	/**
	 * Shares out places kept by someone who holds more than one post, to people who hold none: at
	 * most {@code max} at a time (a village does it gradually). The places that go with another post
	 * stay. {@code people} are those of an age to keep a place, best first for the work.
	 */
	public static List<Handover> spread(Society s, List<Ref> people, int max) {
		List<Handover> out = new ArrayList<>();
		for (Establishment e : s.establishments) {
			if (out.size() >= max) {
				break;
			}
			if (!e.open() || e.keeper == null || bound(s, e) || load(s, e.keeper.id) < 2) {
				continue;
			}
			Ref free = null;
			for (Ref r : people) {
				if (r.id != null && load(s, r.id) == 0) {
					free = r;
					break;
				}
			}
			if (free == null) {
				break; // everyone's busy: the busiest will have to manage
			}
			Ref from = e.keeper;
			e.keeper = new Ref(free.id, free.name);
			out.add(new Handover(e, from, e.keeper));
		}
		return out;
	}
}
