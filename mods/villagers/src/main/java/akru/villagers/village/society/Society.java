package akru.villagers.village.society;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A village's society: its customs and values, faiths, how it is governed, its guilds, factions and
 * other groups, its establishments, holidays, the events that shaped it, and its politics.
 *
 * <p>Plain data, saved as JSON (in the world save and in state files). People are {@link Ref}s.
 */
public final class Society {
	public static final Gson GSON = new GsonBuilder().registerTypeAdapterFactory(LenientEnums.INSTANCE).disableHtmlEscaping().create();

	/** Where it came from: "recorded" (made when the village was first seen), "generated" or "loaded". */
	@Nullable
	public String origin;
	/** When monsters last killed someone here. */
	@Nullable
	public String lastAttack;
	/** When the government last fell or was reformed in play. */
	@Nullable
	public String lastUpheaval;
	public Customs customs = new Customs();
	public List<Faith> faiths = new ArrayList<>();
	public Governance governance = new Governance();
	public List<Organization> organizations = new ArrayList<>();
	public List<Establishment> establishments = new ArrayList<>();
	public List<Festival> festivals = new ArrayList<>();
	/** Events that shaped the village, oldest first. */
	public List<HistoricalEvent> events = new ArrayList<>();
	public List<Tie> ties = new ArrayList<>();
	public List<Issue> issues = new ArrayList<>();

	public static Society fromJson(String json) {
		Society s = GSON.fromJson(json, Society.class);
		return s == null ? new Society() : s.normalise();
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	public Society copy() {
		return fromJson(toJson());
	}

	/** Fill in anything missing or unreadable so the rest of the code can rely on it. */
	public Society normalise() {
		if (customs == null) customs = new Customs();
		if (customs.values == null) customs.values = new java.util.LinkedHashMap<>();
		if (customs.foods == null) customs.foods = new ArrayList<>();
		if (customs.taboos == null) customs.taboos = new ArrayList<>();
		if (customs.sayings == null) customs.sayings = new ArrayList<>();
		if (faiths == null) faiths = new ArrayList<>();
		if (governance == null) governance = new Governance();
		if (governance.type == null) governance.type = GovernmentType.ELDER_COUNCIL;
		if (governance.council == null) governance.council = new ArrayList<>();
		if (governance.policies == null) governance.policies = new java.util.LinkedHashMap<>();
		if (governance.terms == null) governance.terms = new ArrayList<>();
		if (governance.laws == null) governance.laws = new ArrayList<>();
		if (organizations == null) organizations = new ArrayList<>();
		if (establishments == null) establishments = new ArrayList<>();
		if (festivals == null) festivals = new ArrayList<>();
		if (events == null) events = new ArrayList<>();
		if (ties == null) ties = new ArrayList<>();
		if (issues == null) issues = new ArrayList<>();
		for (Faith f : faiths) {
			if (f.focus == null) f.focus = Faith.Focus.ANCESTORS;
			if (f.tenets == null) f.tenets = new ArrayList<>();
			if (f.taboos == null) f.taboos = new ArrayList<>();
		}
		for (Organization o : organizations) {
			if (o.kind == null) o.kind = Organization.Kind.SOCIETY;
			if (o.members == null) o.members = new ArrayList<>();
		}
		for (Establishment e : establishments) {
			if (e.kind == null) e.kind = Establishment.Kind.WORKSHOP;
			if (e.status == null) e.status = Establishment.Status.OPEN;
		}
		for (Festival f : festivals) {
			if (f.kind == null) f.kind = Festival.Kind.SEASONAL;
			if (f.customs == null) f.customs = new ArrayList<>();
		}
		for (HistoricalEvent e : events) {
			if (e.kind == null) e.kind = HistoricalEvent.Kind.OTHER;
			if (e.people == null) e.people = new ArrayList<>();
		}
		for (Tie t : ties) {
			if (t.kind == null) t.kind = Tie.Kind.RIVALRY;
		}
		for (Issue i : issues) {
			if (i.supporters == null) i.supporters = new ArrayList<>();
			if (i.opponents == null) i.opponents = new ArrayList<>();
		}
		for (Governance.Term t : governance.terms) {
			if (t.type == null) t.type = governance.type;
		}
		return this;
	}

	public boolean isEmpty() {
		return faiths.isEmpty() && governance.leader == null && governance.terms.isEmpty() && organizations.isEmpty()
				&& establishments.isEmpty() && festivals.isEmpty() && events.isEmpty() && customs.values.isEmpty();
	}

	// ------------------------------------------------------------------ lookups

	@Nullable
	public Faith mainFaith() {
		Faith best = null;
		for (Faith f : faiths) {
			if (best == null || f.share > best.share) {
				best = f;
			}
		}
		return best;
	}

	@Nullable
	public Faith faith(@Nullable String key) {
		for (Faith f : faiths) {
			if (f.key != null && f.key.equals(key)) {
				return f;
			}
		}
		return null;
	}

	@Nullable
	public Organization organization(@Nullable String key) {
		for (Organization o : organizations) {
			if (o.key != null && o.key.equals(key)) {
				return o;
			}
		}
		return null;
	}

	@Nullable
	public Establishment establishment(@Nullable String key) {
		for (Establishment e : establishments) {
			if (e.key != null && e.key.equals(key)) {
				return e;
			}
		}
		return null;
	}

	/** Display name of a party in a tie or issue: an organization, a family or a faith. */
	public String partyName(String key) {
		if (key == null) {
			return "?";
		}
		if (key.startsWith("family:")) {
			return "the " + key.substring(7) + " family";
		}
		Organization o = organization(key);
		if (o != null) {
			return o.name;
		}
		Faith f = faith(key);
		return f != null ? f.name : key;
	}

	/** Every person reference, so they can be remapped or checked. */
	public List<Ref> refs() {
		List<Ref> out = new ArrayList<>();
		for (Faith f : faiths) {
			add(out, f.founder);
			add(out, f.head);
		}
		add(out, governance.leader);
		governance.council.forEach(r -> add(out, r));
		governance.terms.forEach(t -> add(out, t.person));
		governance.laws.forEach(l -> add(out, l.by));
		for (Organization o : organizations) {
			add(out, o.founder);
			add(out, o.leader);
			o.members.forEach(r -> add(out, r));
		}
		for (Establishment e : establishments) {
			add(out, e.founder);
			add(out, e.keeper);
		}
		events.forEach(e -> e.people.forEach(r -> add(out, r)));
		return out;
	}

	private static void add(List<Ref> out, @Nullable Ref r) {
		if (r != null) {
			out.add(r);
		}
	}

	/** Change every person id (e.g. state-file keys to profile ids). Ids mapped to null stay as names only. */
	public void remap(Function<String, String> ids) {
		java.util.Set<Ref> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (Ref r : refs()) {
			if (r.id != null && done.add(r)) {
				r.id = ids.apply(r.id);
			}
		}
	}

	// ------------------------------------------------------------------ a person and the society

	/** What {@code personId} is or was in this society: offices, memberships, places they keep. */
	public List<String> rolesOf(String personId) {
		List<String> out = new ArrayList<>();
		if (governance.leader != null && governance.leader.is(personId)) {
			out.add(governance.title() + (governance.since != null ? " (since " + governance.since + ")" : ""));
		}
		for (Ref r : governance.council) {
			if (r.is(personId) && (governance.leader == null || !governance.leader.is(personId))) {
				out.add("Member of the " + (governance.councilName != null ? governance.councilName : "council"));
			}
		}
		for (Governance.Term t : governance.terms) {
			if (t.person != null && t.person.is(personId) && t.to != null) {
				out.add("Was " + t.title + ", " + t.from + "–" + t.to);
			}
		}
		for (Faith f : faiths) {
			if (f.head != null && f.head.is(personId)) {
				out.add(f.clergyTitle + " of " + f.name);
			}
			if (f.founder != null && f.founder.is(personId)) {
				out.add("Founded " + f.name);
			}
		}
		for (Organization o : organizations) {
			if (o.leader != null && o.leader.is(personId)) {
				out.add(o.title() + " of " + o.name);
			} else if (o.members.stream().anyMatch(r -> r.is(personId))) {
				out.add("Member of " + o.name);
			}
			if (o.founder != null && o.founder.is(personId)) {
				out.add("Founded " + o.name + " (" + o.founded + ")");
			}
		}
		for (Establishment e : establishments) {
			if (e.keeper != null && e.keeper.is(personId) && e.open()) {
				out.add((e.kind.keeperTitle() != null ? e.kind.keeperTitle() : "Keeper") + " of " + e.name);
			}
			if (e.founder != null && e.founder.is(personId)) {
				out.add("Founded " + e.name + " (" + e.founded + ")");
			}
		}
		return out;
	}

	/**
	 * Someone has died or left: end their offices and memberships. Successors are not chosen here.
	 * Returns what changed, as chronicle text (undated).
	 */
	public List<String> vacate(String personId, String date, String how) {
		List<String> lines = new ArrayList<>();
		if (governance.leader != null && governance.leader.is(personId)) {
			Governance.Term t = governance.currentTerm();
			if (t != null && t.person != null && t.person.is(personId)) {
				t.to = date;
				t.ended = how;
			}
			lines.add("The office of " + governance.title() + " fell vacant when " + governance.leader.name + " " + how + ".");
			governance.leader = null;
		}
		governance.council.removeIf(r -> r.is(personId));
		for (Faith f : faiths) {
			if (f.head != null && f.head.is(personId)) {
				lines.add(f.name + " lost its " + f.clergyTitle + ", " + f.head.name + ".");
				f.head = null;
			}
		}
		for (Organization o : organizations) {
			o.members.removeIf(r -> r.is(personId));
			if (o.leader != null && o.leader.is(personId)) {
				o.leader = o.members.isEmpty() ? null : o.members.get(0);
				if (o.active()) {
					lines.add(o.leader != null ? o.leader.name + " now leads " + o.name + "." : o.name + " is without a leader.");
				}
			}
		}
		for (Establishment e : establishments) {
			if (e.keeper != null && e.keeper.is(personId)) {
				e.keeper = null;
			}
		}
		return lines;
	}
}
