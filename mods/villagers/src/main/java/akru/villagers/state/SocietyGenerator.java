package akru.villagers.state;

import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Customs;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Issue;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.SocietyTemplate;
import akru.villagers.village.society.Succession;
import akru.villagers.village.society.Tie;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Invents a village's society to go with its people's history: its customs, faiths, leaders and how
 * they came to power, laws, guilds, factions, the militia, establishments, holidays, disasters and
 * good years, feuds, schisms and the questions it argues about today.
 *
 * <p>Runs through the village's history a year at a time, using the people (living and dead) of a
 * {@link Scenario.ScenarioVillage}, so every leader, founder and keeper is someone who was alive and
 * grown when it happened. Events already in the village's society (raids) are kept and have
 * consequences. Pure logic.
 */
public final class SocietyGenerator {
	static final double ADULT = LifeStage.YOUNG_ADULT.startSeasons();
	static final double ELDER = LifeStage.ELDER.startSeasons();

	/** {@code professionSkills}: profession id -> skill id. */
	/**
	 * {@code recordedOnly}: the village is being seen for the first time and has no invented past;
	 * its society starts today, with no founding story.
	 */
	public record Input(String village, SocietyTemplate template, double founded, double now, int startingYear, int seasonLength,
			Map<String, String> professionSkills, long seed, boolean recordedOnly) {
		public Input(String village, SocietyTemplate template, double founded, double now, int startingYear, int seasonLength,
				Map<String, String> professionSkills, long seed) {
			this(village, template, founded, now, startingYear, seasonLength, professionSkills, seed, false);
		}
	}

	/** A person of the village, read from the scenario. */
	static final class P {
		final Scenario.Person person;
		final String key;
		final String name;
		final String family;
		final double birth;
		final double end; // NaN = alive now
		final boolean dead;
		final String profession;
		final float skill;
		final Map<String, Float> pers;
		final Set<String> traits;
		final List<String> parents;

		P(Scenario.Person person, double birth, double end, float skill) {
			this.person = person;
			this.key = person.key;
			this.name = ((person.given != null ? person.given : "?") + " " + (person.family != null ? person.family : "")).trim();
			this.family = person.family != null ? person.family : "";
			this.birth = birth;
			this.end = end;
			this.dead = "dead".equalsIgnoreCase(person.status);
			this.profession = person.profession;
			this.skill = skill;
			this.pers = person.personality != null ? person.personality : Map.of();
			this.traits = person.traits != null ? new HashSet<>(person.traits) : Set.of();
			this.parents = person.parents != null ? person.parents : List.of();
		}

		boolean aliveAt(double t) {
			return birth <= t && (Double.isNaN(end) || t < end);
		}

		boolean livingNow() {
			return Double.isNaN(end);
		}

		double age(double t) {
			return t - birth;
		}

		boolean adultAt(double t) {
			return aliveAt(t) && age(t) >= ADULT;
		}

		float axis(String name) {
			Float f = pers.get(name);
			return f == null ? 0f : f;
		}

		float skillAt(double t) {
			double span = (Double.isNaN(end) ? Double.NaN : end) - birth;
			double ref = Double.isNaN(span) ? Double.NaN : span;
			if (Double.isNaN(ref)) {
				return skill; // the living: as they are now is close enough for history
			}
			return (float) (skill * Math.max(0, Math.min(1, (t - birth - 4) / Math.max(1, ref - 4))));
		}

		Ref ref() {
			return new Ref(key, name);
		}
	}

	private static final class OrgInfo {
		final Organization org;
		final double founded;
		@Nullable String axis;
		float sign;

		OrgInfo(Organization org, double founded) {
			this.org = org;
			this.founded = founded;
		}
	}

	private static final class PlaceInfo {
		final Establishment place;
		final double founded;
		@Nullable final String profession;
		@Nullable Double rebuildAt;

		PlaceInfo(Establishment place, double founded, @Nullable String profession) {
			this.place = place;
			this.founded = founded;
			this.profession = profession;
		}
	}

	private final Scenario.ScenarioVillage sv;
	private final Input in;
	private final SocietyTemplate tpl;
	private final Society s;
	private final Random r;
	private final double F;
	private final double N;
	private final List<P> people = new ArrayList<>();
	private final Map<String, P> byKey = new LinkedHashMap<>();
	private final List<OrgInfo> orgs = new ArrayList<>();
	private final List<PlaceInfo> places = new ArrayList<>();
	private final Map<String, P> faithHeads = new LinkedHashMap<>();
	private final List<Object[]> pendingPeace = new ArrayList<>(); // {Double when, Tie}
	private int keys;
	@Nullable
	private P leader;
	/** When the current leader took office. */
	private double leaderFrom = Double.NaN;
	private float legitimacy = 60f;
	private double nextElection = Double.NaN;
	private boolean reformed;
	private int raidsSeen;
	private boolean famine;

	private SocietyGenerator(Scenario.ScenarioVillage sv, Input in) {
		this.sv = sv;
		this.in = in;
		this.tpl = in.template() != null ? in.template() : SocietyTemplate.DEFAULT;
		this.s = sv.society != null ? sv.society.normalise() : new Society();
		this.r = new Random(in.seed());
		this.F = in.founded();
		this.N = in.now();
	}

	/** Give {@code sv} a society (keeping events already in it, like raids). */
	public static Society populate(Scenario.ScenarioVillage sv, Input in) {
		SocietyGenerator g = new SocietyGenerator(sv, in);
		g.run();
		g.s.origin = in.recordedOnly() ? "recorded" : "generated";
		sv.society = g.s;
		return g.s;
	}

	// ------------------------------------------------------------------ the run

	private void run() {
		for (Scenario.Person p : sv.people) {
			double birth = parse(p.born);
			if (Double.isNaN(birth) || p.key == null) {
				continue;
			}
			double end = p.isAlive() ? Double.NaN : parse(p.died);
			if (!p.isAlive() && Double.isNaN(end)) {
				end = birth + 1; // gone, date unknown: keep them out of office
			}
			String skillId = p.profession == null ? null : in.professionSkills().get(p.profession);
			float skill = skillId != null && p.skills != null && p.skills.get(skillId) != null ? p.skills.get(skillId) : 30f;
			P person = new P(p, birth, end, skill);
			people.add(person);
			byKey.put(person.key, person);
		}
		people.sort(Comparator.comparingDouble((P p) -> p.birth).thenComparing(p -> p.key));

		customs();
		Faith main = faith(pickFaith(null), "faith-" + (++keys), F, null, 1f);
		governanceStart();
		founding(main);
		templateFestivals(main);

		List<HistoricalEvent> raids = new ArrayList<>();
		for (HistoricalEvent e : s.events) {
			if (e.kind == HistoricalEvent.Kind.RAID) {
				raids.add(e);
			}
		}
		int y0 = (int) Math.floor(F / 4);
		int y1 = (int) Math.floor((N - 1e-6) / 4);
		for (int y = y0; y <= y1; y++) {
			double ys = Math.max(F, y * 4.0);
			double ye = Math.min(N, y * 4.0 + 4);
			if (ys >= N - 0.01) {
				break;
			}
			leadership(ys, ye);
			faithHeads(ys, ye);
			for (HistoricalEvent raid : raids) {
				double t = parse(raid.date);
				if (t >= ys && t < ye) {
					afterRaid(raid, t);
				}
			}
			if (y > y0) {
				fortune(y, ys, ye);
			}
			growth(ys, ye);
			politics(ys, ye);
			legitimacy += (58f - legitimacy) * 0.15f;
		}
		finish();
	}

	// ------------------------------------------------------------------ customs and faith

	private void customs() {
		Customs c = Society.GSON.fromJson(Society.GSON.toJson(tpl.customs != null ? tpl.customs : SocietyTemplate.DEFAULT.customs), Customs.class);
		if (c.foods == null) c.foods = new ArrayList<>();
		if (c.taboos == null) c.taboos = new ArrayList<>();
		if (c.sayings == null) c.sayings = new ArrayList<>();
		c.values = new LinkedHashMap<>();
		for (CultureValue v : CultureValue.values()) {
			c.setValue(v, round(tpl.value(v) + (float) (r.nextGaussian() * 0.1)));
		}
		c.outsiders = clamp1(tpl.attitude("outsiders") + (float) (r.nextGaussian() * 0.15));
		c.trade = clamp1(tpl.attitude("trade") + (float) (r.nextGaussian() * 0.15));
		c.violence = clamp1(tpl.attitude("violence") + (float) (r.nextGaussian() * 0.15));
		s.customs = c;
	}

	private Faith pickFaith(@Nullable String except) {
		List<Faith> options = new ArrayList<>(tpl.faiths);
		options.removeIf(f -> f.name.equals(except));
		if (options.isEmpty()) {
			options = SocietyTemplate.DEFAULT.faiths;
		}
		// the first listed is the culture's main faith: likelier
		return r.nextDouble() < 0.65 ? options.get(0) : options.get(r.nextInt(options.size()));
	}

	private Faith faith(Faith template, String key, double t, @Nullable P founder, float share) {
		Faith f = Society.GSON.fromJson(Society.GSON.toJson(template), Faith.class);
		f.key = key;
		f.founded = fmt(t);
		f.founder = founder != null ? founder.ref() : null;
		f.share = share;
		f.devotion = round100(30 + s.customs.value(CultureValue.PIETY) * 55 + (float) r.nextGaussian() * 8);
		if (f.tenets == null) f.tenets = new ArrayList<>();
		if (f.taboos == null) f.taboos = new ArrayList<>();
		s.faiths.add(f);
		return f;
	}

	private void faithHeads(double ys, double ye) {
		for (Faith f : s.faiths) {
			P head = faithHeads.get(f.key);
			double start = ys;
			if (head != null && !Double.isNaN(head.end) && head.end < ye) {
				start = head.end + gap(head.end);
				head = null;
				faithHeads.remove(f.key);
			}
			final double at = start;
			if (head == null && parse(f.founded) <= at) {
				P next = best(adultsAt(at), p -> ("minecraft:cleric".equals(p.profession) ? 2 : 0) + (p.traits.contains("pious") ? 1.5 : 0)
						- p.axis("curiosity") * (f.splitFrom == null ? 0.5 : -0.5) + Math.min(p.age(at), 26) / 26.0);
				if (next != null) {
					faithHeads.put(f.key, next);
					past(next, at, "Became " + f.clergyTitle + " of " + f.name + ".");
				}
			}
		}
	}

	// ------------------------------------------------------------------ founding and governance

	private void governanceStart() {
		Governance g = s.governance;
		g.type = pickGovernment(null);
		g.leaderTitle = tpl.leaderTitle(g.type);
		g.councilName = councilName(g.type);
		g.termYears = g.type == GovernmentType.ELECTED_MAYOR ? 2 + r.nextInt(3) : 0;
	}

	private GovernmentType pickGovernment(@Nullable GovernmentType except) {
		Map<GovernmentType, Double> w = new LinkedHashMap<>();
		Customs c = s.customs;
		for (GovernmentType t : GovernmentType.values()) {
			if (t == except) {
				continue;
			}
			double weight = tpl.governmentWeight(t);
			weight *= switch (t) {
				case ELDER_COUNCIL -> 0.6 + c.value(CultureValue.TRADITION);
				case ELECTED_MAYOR -> 0.6 + c.value(CultureValue.FREEDOM);
				case HEREDITARY_CHIEF -> 0.6 + c.value(CultureValue.HONOUR);
				case GUILD_OLIGARCHY -> 0.6 + c.value(CultureValue.WEALTH);
				case THEOCRACY -> 0.4 + c.value(CultureValue.PIETY) * 1.2;
				case STRONGMAN -> 0.4 + c.value(CultureValue.MARTIAL) * 1.2;
			};
			w.put(t, weight);
		}
		double total = w.values().stream().mapToDouble(Double::doubleValue).sum();
		if (total <= 0) {
			return except == GovernmentType.ELDER_COUNCIL ? GovernmentType.ELECTED_MAYOR : GovernmentType.ELDER_COUNCIL;
		}
		double roll = r.nextDouble() * total;
		for (var e : w.entrySet()) {
			roll -= e.getValue();
			if (roll <= 0) {
				return e.getKey();
			}
		}
		return w.keySet().iterator().next();
	}

	private String councilName(GovernmentType type) {
		return switch (type) {
			case ELDER_COUNCIL -> "Council of Elders";
			case GUILD_OLIGARCHY -> "Guild Council";
			case THEOCRACY -> "Circle of the Faithful";
			case HEREDITARY_CHIEF -> "Chief's Advisers";
			case STRONGMAN -> "Sworn Companions";
			default -> tpl.councilName != null ? tpl.councilName : "Village Council";
		};
	}

	private void founding(Faith main) {
		double t = F;
		if (in.recordedOnly()) {
			event(t, HistoricalEvent.Kind.OTHER, "The ways of " + in.village() + " were first written down.").text =
					"Its people follow " + main.name + ".";
			place(Establishment.Kind.WELL, "The Village Well", "The village's well.", t, null, null, false);
			place(Establishment.Kind.SHRINE, in.village() + " Shrine", "A small shrine of " + main.name + (main.symbol != null ? ", marked with " + main.symbol : "") + ".",
					t, null, null, false).faith = main.key;
			appoint(t, null, true);
			return;
		}
		List<P> founders = adultsAt(t + 0.01);
		founders.sort(Comparator.comparingDouble((P p) -> -p.age(t)));
		List<String> families = new ArrayList<>();
		for (P p : founders) {
			if (!p.family.isEmpty() && !families.contains(p.family) && families.size() < 3) {
				families.add(p.family);
			}
		}
		HistoricalEvent e = event(t, HistoricalEvent.Kind.FOUNDING, in.village() + " was founded"
				+ (families.isEmpty() ? "." : " by the " + join(families) + " families."));
		e.text = "They brought with them " + main.name + ".";
		for (P p : founders.subList(0, Math.min(4, founders.size()))) {
			e.people.add(p.ref());
			past(p, t, "Helped found " + in.village() + ".");
		}
		place(Establishment.Kind.WELL, "The Village Well", "Dug by the founders in the first season.", t + 0.05, null, null, false);
		place(Establishment.Kind.SHRINE, in.village() + " Shrine", "A small shrine of " + main.name + (main.symbol != null ? ", marked with " + main.symbol : "") + ".",
				t + 0.3, founders.isEmpty() ? null : founders.get(0), null, false).faith = main.key;
		appoint(t + 0.02, null, true);
	}

	private void templateFestivals(Faith main) {
		for (Festival tf : tpl.festivals) {
			if (tf.faith != null && !tf.faith.equals(main.name)) {
				continue; // another faith's holy day
			}
			Festival f = Society.GSON.fromJson(Society.GSON.toJson(tf), Festival.class);
			f.key = "fest-" + (++keys);
			f.faith = tf.faith != null ? main.key : null;
			f.since = fmt(Math.min(F + 0.5, N - 0.001));
			f.when = clampWhen(f.when);
			if (f.customs == null) f.customs = new ArrayList<>();
			s.festivals.add(f);
		}
		// founding day, from the first anniversary
		if (N - F > 4.2) {
			CalendarDate d = date(F);
			Festival f = festival(Festival.Kind.FOUNDING, in.village() + " Day", d.season().code() + d.day(), 1,
					"The founding of " + in.village() + " is remembered with a feast and the founders' names are read out.",
					"First held on the first anniversary of the founding.", F + 4);
			f.customs.add("the founders' names are read aloud");
		}
	}

	/** Pick and install a leader at {@code at}. */
	private void appoint(double at, @Nullable P previous, boolean first) {
		Governance g = s.governance;
		List<P> adults = adultsAt(at);
		if (adults.isEmpty()) {
			leader = null;
			return;
		}
		List<Succession.Candidate> cands = new ArrayList<>();
		for (P p : adults) {
			cands.add(candidate(p, at));
		}
		Succession.Outcome o = g.type == GovernmentType.ELECTED_MAYOR
				? Succession.elect(cands, null, legitimacy, r)
				: Succession.choose(g.type, cands, previous != null ? previous.key : null, this::parentsOf, r);
		if (o.leader() == null) {
			leader = null;
			return;
		}
		P p = byKey.get(o.leader().id());
		startTerm(p, at);
		HistoricalEvent.Kind kind = g.type == GovernmentType.ELECTED_MAYOR ? HistoricalEvent.Kind.ELECTION : HistoricalEvent.Kind.SUCCESSION;
		String title;
		if (first && in.recordedOnly()) {
			title = p.name + " was " + g.title() + " of " + in.village() + " when its ways were first written down.";
		} else if (first) {
			title = p.name + " became the first " + g.title() + " of " + in.village() + ".";
		} else if (g.type == GovernmentType.ELECTED_MAYOR) {
			title = p.name + " was elected " + g.title() + (o.runnerUp() != null ? ", ahead of " + o.runnerUp().name() : "") + ".";
		} else {
			title = p.name + " became " + g.title() + " " + o.how() + ".";
		}
		HistoricalEvent e = event(at, kind, title);
		e.people.add(p.ref());
		if (g.type == GovernmentType.ELECTED_MAYOR) {
			nextElection = at + g.termYears * 4.0;
			legitimacy = 60f + (float) r.nextDouble() * 15f;
		} else if (g.type == GovernmentType.HEREDITARY_CHIEF && o.how().startsWith("founding a new line")) {
			legitimacy = 40f;
			e.kind = HistoricalEvent.Kind.SUCCESSION;
			e.text = "With no heir to the line, there was a season of quarrels before the village settled on the " + p.family + " family.";
		}
	}

	private void startTerm(P p, double at) {
		Governance g = s.governance;
		Governance.Term t = new Governance.Term();
		t.person = p.ref();
		t.title = g.title();
		t.type = g.type;
		t.from = fmt(at);
		g.terms.add(t);
		g.since = t.from;
		leader = p;
		leaderFrom = at;
		past(p, at, "Became " + g.title() + " of " + in.village() + ".");
	}

	/**
	 * Before anything happens at {@code t}: if the leader died or left before then (possible when they
	 * took office part-way through a year), end their term then and let the next one take over.
	 */
	private void settle(double t) {
		for (int guard = 0; guard < 6 && leader != null && !Double.isNaN(leader.end) && leader.end <= t; guard++) {
			P old = leader;
			endTerm(old.end, old.dead ? "died" : "moved away");
			appoint(old.end + gap(old.end), old, false);
		}
	}

	/** The leader in office at {@code t}, if any. */
	@Nullable
	private P leaderAt(double t) {
		return leader != null && leaderFrom <= t && leader.aliveAt(t) ? leader : null;
	}

	private void endTerm(double at, String how) {
		at = Math.max(at, leaderFrom);
		Governance.Term t = s.governance.currentTerm();
		if (t != null) {
			t.to = fmt(at);
			t.ended = how;
		}
		if (leader != null && !how.equals("died") && !how.equals("moved away")) {
			past(leader, at, capital(how.startsWith("lost") || how.startsWith("overthrown") || how.startsWith("stepped") ? how : "left office: " + how) + ".");
		}
		leader = null;
	}

	private void leadership(double ys, double ye) {
		Governance g = s.governance;
		for (int guard = 0; guard < 6; guard++) {
			if (leader == null) {
				appoint(ys, null, g.terms.isEmpty());
				if (leader == null) {
					return;
				}
			}
			if (!Double.isNaN(leader.end) && leader.end < ye) {
				P old = leader;
				double at = old.end + gap(old.end);
				endTerm(old.end, old.dead ? "died" : "moved away");
				appoint(at, old, false);
				continue;
			}
			break;
		}
		if (leader == null) {
			return;
		}
		// old leaders step down (not mayors: they wait for the vote)
		if (g.type != GovernmentType.ELECTED_MAYOR && leader.age(ys) > ELDER + 1.5 && r.nextDouble() < 0.4) {
			P old = leader;
			double at = Math.max(ys + 0.1, leaderFrom + 0.05);
			settle(at);
			if (leader == old && at < ye && at < N - 0.01 && old.aliveAt(at)) {
				endTerm(at, "stepped down in old age");
				event(at, HistoricalEvent.Kind.SUCCESSION, old.name + " stepped down as " + g.title() + ".").people.add(old.ref());
				appoint(at + 0.02, old, false);
			}
		}
		if (g.type == GovernmentType.ELECTED_MAYOR && !Double.isNaN(nextElection) && nextElection < ye && nextElection < N - 0.01) {
			election(nextElection);
		}
		if (g.type == GovernmentType.STRONGMAN && leader != null && r.nextDouble() < 0.2) {
			double at = Math.max(ys + r.nextDouble() * (ye - ys) * 0.8, leaderFrom + 0.02);
			settle(at);
			P current = leader;
			if (current != null && at < ye && at < N - 0.01 && current.aliveAt(at) && leaderFrom < at) {
				P challenger = best(adultsAt(at), p -> p == current ? -1e9 : Succession.might(candidate(p, at)));
				if (challenger != null && Succession.might(candidate(challenger, at)) > Succession.might(candidate(current, at)) + 0.25) {
					endTerm(at, "overthrown by " + challenger.name);
					startTerm(challenger, at + 0.005);
					HistoricalEvent e = event(at, HistoricalEvent.Kind.COUP, challenger.name + " overthrew " + current.name + " and took the title of " + g.title() + ".");
					e.people.add(challenger.ref());
					e.people.add(current.ref());
					legitimacy = 35f;
				}
			}
		}
	}

	private void election(double at) {
		Governance g = s.governance;
		settle(at);
		if (leader != null && at <= leaderFrom) {
			nextElection = leaderFrom + Math.max(1, g.termYears) * 4.0;
			return;
		}
		List<P> adults = adultsAt(at);
		if (adults.isEmpty()) {
			return;
		}
		List<Succession.Candidate> cands = new ArrayList<>();
		Succession.Candidate incumbent = null;
		for (P p : adults) {
			Succession.Candidate c = candidate(p, at);
			cands.add(c);
			if (p == leader) {
				incumbent = c;
			}
		}
		Succession.Outcome o = Succession.elect(cands, incumbent, legitimacy, r);
		nextElection = at + g.termYears * 4.0;
		if (o.leader() == null) {
			return;
		}
		P winner = byKey.get(o.leader().id());
		if (winner == leader) {
			HistoricalEvent e = event(at, HistoricalEvent.Kind.ELECTION, winner.name + " was re-elected " + g.title()
					+ (o.runnerUp() != null ? ", ahead of " + o.runnerUp().name() : "") + ".");
			e.people.add(winner.ref());
			legitimacy = Math.min(90f, legitimacy + 8f);
			return;
		}
		P loser = leader;
		if (loser != null) {
			endTerm(at, "lost the election to " + winner.name);
		}
		startTerm(winner, at);
		HistoricalEvent e = event(at, HistoricalEvent.Kind.ELECTION, winner.name + " was elected " + g.title()
				+ (loser != null ? ", unseating " + loser.name : o.runnerUp() != null ? ", ahead of " + o.runnerUp().name() : "") + ".");
		e.people.add(winner.ref());
		if (loser != null) {
			e.people.add(loser.ref());
		}
		legitimacy = 60f + (float) r.nextDouble() * 15f;
	}

	private Succession.Candidate candidate(P p, double t) {
		boolean clergy = "minecraft:cleric".equals(p.profession) || faithHeads.containsValue(p);
		boolean guildLeader = false;
		for (OrgInfo o : orgs) {
			if (o.org.kind == Organization.Kind.GUILD && o.founded <= t && guildLeaderAt(o, t) == p) {
				guildLeader = true;
			}
		}
		return new Succession.Candidate(p.key, p.name, p.age(t), p.skillAt(t), p.axis("boldness"), p.axis("warmth"), p.axis("temper"),
				p.axis("diligence"), p.axis("curiosity"), p.traits.contains("pious"), clergy, guildLeader);
	}

	private List<String> parentsOf(String key) {
		P p = byKey.get(key);
		return p == null ? List.of() : p.parents;
	}

	// ------------------------------------------------------------------ raids, disasters, good years

	private void afterRaid(HistoricalEvent raid, double t) {
		raidsSeen++;
		boolean hadMilitia = org(Organization.Kind.MILITIA) != null;
		legitimacy -= (hadMilitia ? 2 : 5) + 4 * raid.deaths;
		s.customs.setValue(CultureValue.MARTIAL, s.customs.value(CultureValue.MARTIAL) + 0.04f);
		s.customs.outsiders = clamp1(s.customs.outsiders - 0.05f);
		List<String> after = new ArrayList<>();
		if (!hadMilitia) {
			Organization m = militia(t + 0.25);
			if (m != null) {
				after.add("the villagers formed " + m.name);
			}
		}
		if (place(Establishment.Kind.WATCHTOWER) == null && r.nextDouble() < 0.7) {
			Establishment w = place(Establishment.Kind.WATCHTOWER, pick(List.of("The Watchtower", "The North Tower", "The Lookout")),
					"Built after the raid of " + raid.date + " to watch the dark.", t + 0.5, best(adultsAt(t + 0.5), p -> p.axis("boldness")), null, true);
			if (w != null) {
				after.add("a watchtower was raised");
			}
		}
		if (raid.deaths > 0 && festival(Festival.Kind.REMEMBRANCE) == null && t + 4 < N) {
			CalendarDate d = date(t);
			festival(Festival.Kind.REMEMBRANCE, pick(List.of("Night of Lanterns", "The Long Watch", "Ember Vigil", "Remembrance Night")),
					d.season().code() + d.day(), 1, "Candles are set out for each villager lost to the raid of " + raid.date + ".",
					"In memory of those killed in the raid of " + raid.date + ".", t + 4).customs.add("a candle for every name");
		}
		if (r.nextDouble() < 0.5) {
			law(t + 0.4, "The Night Watch", "Every able adult takes a turn on the night watch.", "after the raid of " + raid.date);
		}
		if (!after.isEmpty()) {
			raid.text = (raid.text == null ? "" : raid.text + " ") + "Afterwards, " + join(after) + ".";
		}
	}

	private void fortune(int y, double ys, double ye) {
		double roll = r.nextDouble();
		if (roll >= 0.32) {
			return;
		}
		HistoricalEvent.Kind kind;
		if (roll < 0.16) {
			kind = pick(List.of(HistoricalEvent.Kind.GOOD_HARVEST, HistoricalEvent.Kind.GOOD_HARVEST, HistoricalEvent.Kind.PROSPERITY,
					HistoricalEvent.Kind.VISITORS, HistoricalEvent.Kind.DISCOVERY));
		} else {
			List<HistoricalEvent.Kind> hazards = new ArrayList<>();
			for (String h : tpl.hazards) {
				HistoricalEvent.Kind k = kind(h);
				if (k != null) {
					hazards.add(k);
				}
			}
			kind = hazards.isEmpty() ? HistoricalEvent.Kind.HARSH_WINTER : pick(hazards);
		}
		int season = switch (kind) {
			case HARSH_WINTER, FAMINE -> 3;
			case DROUGHT -> 1;
			case GOOD_HARVEST -> 2;
			default -> r.nextInt(4);
		};
		double t = y * 4.0 + season + r.nextDouble() * 0.9;
		if (t < ys || t >= ye || t >= N - 0.01) {
			return;
		}
		switch (kind) {
			case FIRE -> {
				List<PlaceInfo> burnable = places.stream().filter(pi -> pi.place.open() && pi.founded < t
						&& pi.place.kind != Establishment.Kind.WELL && pi.place.kind != Establishment.Kind.CEMETERY).toList();
				HistoricalEvent e = event(t, kind, "Fire broke out in the night.");
				if (!burnable.isEmpty() && r.nextDouble() < 0.6) {
					PlaceInfo pi = pick(burnable);
					pi.place.status = Establishment.Status.RUINED;
					pi.place.closed = fmt(t);
					e.title = "Fire destroyed " + pi.place.name + ".";
					if (r.nextDouble() < 0.7) {
						pi.rebuildAt = t + 2 + r.nextDouble() * 4;
					}
				}
				legitimacy -= 5;
				if (r.nextDouble() < 0.6) {
					law(t + 0.2, "The Lantern Law", "No open flames in thatched houses after dark.", "after the fire of " + fmt(t));
				}
			}
			case FLOOD -> {
				event(t, kind, pick(List.of("The stream burst its banks and flooded the lower fields.", "Heavy rains flooded the village for a week.")));
				legitimacy -= 3;
				if (r.nextDouble() < 0.4) {
					law(t + 0.3, "High Ground", "No new house may be built on the low fields.", "after the flood of " + fmt(t));
				}
			}
			case FAMINE -> {
				event(t, kind, "The harvest failed and the village went hungry.");
				legitimacy -= 8;
				famine = true;
				if (place(Establishment.Kind.GRANARY) == null) {
					place(Establishment.Kind.GRANARY, "The Common Granary", "Built so that no winter finds the stores empty again.", t + 0.6,
							best(adultsAt(t + 0.6), p -> p.axis("diligence")), null, true);
				}
				law(t + 0.5, "The Granary Tithe", "A tenth of every harvest goes to the common granary.", "after the famine of " + fmt(t));
			}
			case SICKNESS -> {
				HistoricalEvent e = event(t, kind, "A fever spread through the village.");
				for (P p : people) {
					if (p.dead && p.end >= t && p.end < t + 1.5 && p.person.deathCause != null
							&& (p.person.deathCause.contains("fever") || p.person.deathCause.contains("sickness") || p.person.deathCause.contains("illness"))) {
						e.deaths++;
						e.people.add(p.ref());
					}
				}
				if (e.deaths > 0) {
					e.text = "It claimed " + e.deaths + (e.deaths == 1 ? " life." : " lives.");
				}
				legitimacy -= 4 + 2 * e.deaths;
				if (place(Establishment.Kind.HEALER) == null && r.nextDouble() < 0.6) {
					place(Establishment.Kind.HEALER, "The House of Healing", "Opened after the fever of " + fmt(t) + ".", t + 0.5,
							best(adultsAt(t + 0.5), p -> "minecraft:cleric".equals(p.profession) ? 2 : p.axis("warmth")), "minecraft:cleric", true);
				}
				if (r.nextDouble() < 0.4) {
					law(t + 0.3, "The Fever Rule", "The sick are tended apart until the fever passes.", "after the fever of " + fmt(t));
				}
			}
			case HARSH_WINTER -> {
				event(t, kind, pick(List.of("A bitter winter; firewood ran short and the well froze.", "Snow buried the village for a month.")));
				legitimacy -= 3;
			}
			case DROUGHT -> {
				event(t, kind, "No rain fell all summer and the wells ran low.");
				legitimacy -= 5;
				if (r.nextDouble() < 0.5) {
					law(t + 0.3, "Well Shares", "In dry summers, water is drawn from the well by turns.", "after the drought of " + fmt(t));
				}
			}
			case STORM -> {
				event(t, kind, "A great storm tore roofs from houses.");
				legitimacy -= 2;
			}
			case GOOD_HARVEST -> {
				event(t, kind, pick(List.of("A bountiful harvest filled every store.", "The best harvest anyone could remember.")));
				legitimacy += 5;
				if (festival(Festival.Kind.HARVEST) == null && t + 4 < N && r.nextDouble() < 0.5) {
					CalendarDate d = date(t);
					festival(Festival.Kind.HARVEST, "Harvest Home", d.season().code() + d.day(), 2, "The whole village eats together to give thanks for the harvest.",
							"First held after the great harvest of year " + d.year() + ".", t + 0.1).customs.add("a long table in the square");
				}
			}
			case PROSPERITY -> {
				event(t, kind, "A year of plenty; new houses went up.");
				legitimacy += 4;
			}
			case VISITORS -> {
				event(t, kind, pick(List.of("Traders from a distant land passed through and stayed a season.", "A troupe of travelling players wintered in the village.")));
				s.customs.trade = clamp1(s.customs.trade + 0.05f);
				if (place(Establishment.Kind.MARKET) != null && festival(Festival.Kind.FAIR) == null && t + 4 < N && r.nextDouble() < 0.6) {
					festival(Festival.Kind.FAIR, in.village() + " Fair", "Su" + Math.min(in.seasonLength(), 10), 3,
							"Traders come from all around to buy and sell.", "Began after the visit of traders in year " + date(t).year() + ".", t + 1);
				}
			}
			case DISCOVERY -> event(t, kind, pick(List.of("A seam of iron was found in the hills nearby.", "A clear spring was found beyond the fields.",
					"Clay good for bricks was found by the stream.", "An old ruin was found in the woods; nobody knows who built it.")));
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ growth: places and groups

	private void growth(double ys, double ye) {
		double t = ys + r.nextDouble() * (ye - ys) * 0.9;
		if (t >= N - 0.01) {
			return;
		}
		List<P> adults = adultsAt(t);
		long pop = people.stream().filter(p -> p.aliveAt(t)).count();

		for (PlaceInfo pi : places) {
			if (pi.rebuildAt != null && pi.rebuildAt < ye && pi.rebuildAt < N - 0.01) {
				pi.place.status = Establishment.Status.OPEN;
				pi.place.closed = null;
				event(pi.rebuildAt, HistoricalEvent.Kind.CONSTRUCTION, pi.place.name + " was rebuilt.");
				pi.rebuildAt = null;
			}
		}
		if (place(Establishment.Kind.CEMETERY) == null) {
			for (P p : people) {
				if (p.dead && p.end >= F && p.end < ye && p.end < N - 0.01) {
					place(Establishment.Kind.CEMETERY, pick(List.of("The Burial Ground", "The Quiet Field", in.village() + " Barrows")),
							"Where " + in.village() + " buries its dead. " + p.name + " was the first laid to rest here.", p.end + 0.01, null, null, false);
					break;
				}
			}
		}
		if (adults.isEmpty()) {
			return;
		}
		if (pop >= 6 && place(Establishment.Kind.TAVERN) == null && r.nextDouble() < 0.45) {
			P founder = best(adults, p -> p.axis("warmth") + (p.traits.contains("gossip") ? 0.5 : 0) + r.nextDouble() * 0.3);
			String word = pick(tpl.tavernWords.isEmpty() ? SocietyTemplate.DEFAULT.tavernWords : tpl.tavernWords);
			place(Establishment.Kind.TAVERN, "The " + pick(List.of("Crooked", "Golden", "Sleeping", "Laughing", "Red", "Old", "Merry", "Silver", "Drowsy")) + " " + word,
					"Where the village drinks, gossips and settles its quarrels.", t, founder, null, true);
		}
		if (pop >= 8 && place(Establishment.Kind.MARKET) == null && r.nextDouble() < 0.5) {
			place(Establishment.Kind.MARKET, pick(List.of(in.village() + " Market", "The Market Cross", "The Market Square")),
					"Stalls are set out here on market days.", t, best(adults, p -> p.traits.contains("greedy") ? 1 : 0 + p.axis("warmth")), null, true);
		}
		if (pop >= 12 && place(Establishment.Kind.TOWN_HALL) == null && r.nextDouble() < 0.35) {
			place(Establishment.Kind.TOWN_HALL, pick(List.of(in.village() + " Hall", "The Moot Hall", "The Council House")),
					"Where the " + s.governance.councilName + " meets.", t, leaderAt(t), null, true);
		}
		long children = people.stream().filter(p -> p.aliveAt(t) && p.age(t) >= 1 && p.age(t) < ADULT).count();
		if (children >= 4 && place(Establishment.Kind.SCHOOL) == null && s.customs.value(CultureValue.KNOWLEDGE) >= 0.4 && r.nextDouble() < 0.4) {
			P teacher = best(adults, p -> ("minecraft:librarian".equals(p.profession) ? 2 : 0) + p.axis("curiosity"));
			place(Establishment.Kind.SCHOOL, "The Schoolhouse", "Children learn letters, numbers and the village's history here.", t, teacher, "minecraft:librarian", true);
		}
		Establishment shrine = place(Establishment.Kind.SHRINE);
		Faith main = s.mainFaith();
		if (pop >= 16 && main != null && shrine != null && shrine.open() && place(Establishment.Kind.TEMPLE) == null
				&& s.customs.value(CultureValue.PIETY) >= 0.5 && r.nextDouble() < 0.3) {
			shrine.status = Establishment.Status.CLOSED;
			shrine.closed = fmt(t);
			shrine.description += " Replaced by the temple.";
			P head = faithHeads.get(main.key);
			Establishment temple = place(Establishment.Kind.TEMPLE, "Temple of " + lowerThe(main.name), "A proper temple of " + main.name + ", raised where the shrine stood.",
					t, head != null && head.adultAt(t) ? head : null, null, true);
			if (temple != null) {
				temple.faith = main.key;
			}
		}
		// guilds and the workshops of each trade
		Map<String, List<P>> byCraft = new LinkedHashMap<>();
		Map<String, List<P>> byProfession = new LinkedHashMap<>();
		for (P p : adults) {
			if (p.profession == null) {
				continue;
			}
			byProfession.computeIfAbsent(p.profession, k -> new ArrayList<>()).add(p);
			String craft = in.professionSkills().get(p.profession);
			if (craft != null) {
				byCraft.computeIfAbsent(craft, k -> new ArrayList<>()).add(p);
			}
		}
		for (var e : byProfession.entrySet()) {
			workshop(e.getKey(), e.getValue(), t);
		}
		for (var e : byCraft.entrySet()) {
			if (e.getValue().size() >= 3 && guild(e.getKey()) == null && r.nextDouble() < 0.5) {
				foundGuild(e.getKey(), e.getValue(), t);
			}
		}
		for (OrgInfo o : orgs) {
			if (o.org.kind == Organization.Kind.GUILD && o.org.hall == null && o.org.influence >= 55 && pop >= 14 && r.nextDouble() < 0.25) {
				Establishment hall = place(Establishment.Kind.GUILD_HALL, o.org.name + " Hall", "Where " + o.org.name + " meets and keeps its records.",
						t, guildLeaderAt(o, t), null, true);
				if (hall != null) {
					hall.organization = o.org.key;
					o.org.hall = hall.key;
				}
			}
		}
		if (org(Organization.Kind.MILITIA) == null && pop >= 10 && s.customs.value(CultureValue.MARTIAL) >= 0.6 && r.nextDouble() < 0.3) {
			militia(t);
		}
		if (org(Organization.Kind.ORDER) == null && main != null && pop >= 10 && s.customs.value(CultureValue.PIETY) >= 0.6 && r.nextDouble() < 0.25) {
			P head = faithHeads.get(main.key);
			if (head != null && head.adultAt(t)) {
				Organization o = organization(Organization.Kind.ORDER, "Keepers of " + lowerThe(main.name), "Tend the shrine, keep the holy days and teach the tenets.", t, head);
				o.faith = main.key;
				o.motto = main.tenets.isEmpty() ? null : main.tenets.get(0);
			}
		}
		if (pop >= 10 && orgs.stream().filter(o -> o.org.kind == Organization.Kind.SOCIETY).count() < 2 && r.nextDouble() < 0.12) {
			society(t, adults);
		}
		if (pop >= 12 && t - F >= 32 && orgs.stream().noneMatch(o -> o.org.kind == Organization.Kind.FACTION) && r.nextDouble() < 0.3) {
			factions(t, adults);
		}
		// grow or fade
		for (OrgInfo o : orgs) {
			o.org.influence = Math.max(5f, Math.min(95f, o.org.influence + (float) (r.nextGaussian() * 4 + 1.5)));
		}
	}

	private void workshop(String profession, List<P> practitioners, double t) {
		if (profession.equals("minecraft:farmer")) {
			if (practitioners.size() >= 3 && place(Establishment.Kind.MILL) == null && r.nextDouble() < 0.4) {
				P founder = best(practitioners, p -> p.skillAt(t));
				place(Establishment.Kind.MILL, pick(List.of(in.village() + " Mill", "The Old Mill", founder.family + "'s Mill")),
						"Grinds the village's grain.", t, founder, profession, true);
			}
			return;
		}
		for (PlaceInfo pi : places) {
			if (profession.equals(pi.profession)) {
				return;
			}
		}
		if (r.nextDouble() > 0.45) {
			return;
		}
		P founder = best(practitioners, p -> p.skillAt(t));
		String trade = profession.contains(":") ? profession.substring(profession.indexOf(':') + 1) : profession;
		switch (trade) {
			case "librarian" -> place(Establishment.Kind.LIBRARY, in.village() + " Library", "Books, ledgers and the village chronicle are kept here.", t, founder, profession, true);
			case "cleric" -> {
				if (place(Establishment.Kind.HEALER) == null) {
					place(Establishment.Kind.HEALER, "The House of Healing", "The sick and injured are cared for here.", t, founder, profession, true);
				}
			}
			case "fisherman" -> place(Establishment.Kind.DOCK, in.village() + " Jetty", "Boats tie up here and the catch is landed.", t, founder, profession, true);
			default -> {
				String noun = switch (trade) {
					case "armorer" -> "Armoury";
					case "weaponsmith" -> "Forge";
					case "toolsmith" -> "Smithy";
					case "butcher" -> "Butchery";
					case "leatherworker" -> "Tannery";
					case "fletcher" -> "Fletchery";
					case "mason" -> "Stoneyard";
					case "cartographer" -> "Map Room";
					case "shepherd" -> "Weaving Shed";
					default -> "Workshop";
				};
				place(Establishment.Kind.WORKSHOP, founder.family + "'s " + noun, "The " + trade + "'s workshop, passed down in the " + founder.family + " family.",
						t, founder, profession, true);
			}
		}
	}

	public static final Map<String, String> GUILD_NAMES = Map.of(
			"farming", "Growers' Guild", "fishing", "Fishers' Guild", "husbandry", "Herders' Guild", "smithing", "Smiths' Guild",
			"crafting", "Crafters' Guild", "building", "Masons' Lodge", "scholarship", "Scholars' Circle", "healing", "Healers' Fellowship",
			"trading", "Merchants' Guild");

	private void foundGuild(String craft, List<P> practitioners, double t) {
		P founder = best(practitioners, p -> p.skillAt(t) + (p.traits.contains("ambitious") ? 15 : 0));
		Organization g = organization(Organization.Kind.GUILD, GUILD_NAMES.getOrDefault(craft, capital(craft) + " Guild"),
				"Sets the standards of the craft, trains apprentices and speaks for its members.", t, founder);
		g.craft = craft;
		g.motto = pick(List.of("By hand and heart.", "Patience, then mastery.", "What we make, we stand behind.", "Strength in the craft.", "Teach well, work well."));
		g.influence = 25f + practitioners.size() * 4f;
		if (guild(craft) != null && orgs.stream().filter(o -> o.org.kind == Organization.Kind.GUILD).count() >= 2 && r.nextDouble() < 0.3) {
			OrgInfo other = pick(orgs.stream().filter(o -> o.org.kind == Organization.Kind.GUILD && o.org != g).toList());
			tie(g.key, g.name, other.org.key, other.org.name, Tie.Kind.RIVALRY,
					pick(List.of("who should have first call on the village's stores", "prices at the market", "who trains the most apprentices")), t);
		}
	}

	@Nullable
	private Organization militia(double t) {
		List<P> able = adultsAt(t).stream().filter(p -> p.age(t) < ELDER).toList();
		P captain = best(able, p -> p.axis("boldness") + (p.traits.contains("brave") ? 0.5 : 0) + p.skillAt(t) / 200);
		if (captain == null) {
			return null;
		}
		Organization m = organization(Organization.Kind.MILITIA, pick(List.of("the Village Watch", "the Bell Guard", "the " + in.village() + " Militia")),
				"Keeps watch at night and stands between the village and harm.", t, captain);
		m.name = capital(m.name);
		m.motto = pick(List.of("We watch so others sleep.", "Ring the bell, hold the line.", "None shall pass by night."));
		return m;
	}

	private void society(double t, List<P> adults) {
		List<String[]> options = new ArrayList<>(List.of(
				new String[]{"The Lantern Society", "Tellers of old stories; they meet at the tavern on long evenings."},
				new String[]{"The Long Table", "Neighbours who share a meal every week, whatever the season."},
				new String[]{"The Bell Ringers", "They ring the village bell on feast days and in danger."}));
		if (s.customs.value(CultureValue.KNOWLEDGE) > 0.5) {
			options.add(new String[]{"The Starwatchers", "They watch the night sky and keep its calendar."});
		}
		options.removeIf(o -> orgs.stream().anyMatch(x -> x.org.name.equals(o[0])));
		if (options.isEmpty()) {
			return;
		}
		String[] o = pick(options);
		P founder = best(adults, p -> p.axis("warmth") + (p.traits.contains("gossip") ? 0.4 : 0) + r.nextDouble() * 0.5);
		Organization org = organization(Organization.Kind.SOCIETY, o[0], o[1], t, founder);
		Establishment tavern = place(Establishment.Kind.TAVERN);
		if (tavern != null && o[0].equals("The Lantern Society")) {
			org.hall = tavern.key;
		}
	}

	private void factions(double t, List<P> adults) {
		boolean ways = s.customs.value(CultureValue.TRADITION) > 0.55 || s.customs.value(CultureValue.KNOWLEDGE) > 0.55 || r.nextBoolean();
		String axis = ways ? "curiosity" : "warmth";
		String[] a = ways ? new String[]{"The Old Ways", "Keep the customs of the founders and distrust new-fangled ideas."}
				: new String[]{"The Hearthguard", "The village should look after its own first and keep strangers at arm's length."};
		String[] b = ways ? new String[]{"The New Furrow", "Try new methods, new crops and new ideas brought by travellers."}
				: new String[]{"The Open Gate", "Welcome newcomers and trade, and the village will grow strong."};
		P fa = best(adults, p -> -p.axis(axis) + Succession.respect(candidate(p, t)) * 0.3);
		P fb = best(adults, p -> p == fa ? -1e9 : p.axis(axis) + Succession.respect(candidate(p, t)) * 0.3);
		if (fa == null || fb == null) {
			return;
		}
		Organization oa = organization(Organization.Kind.FACTION, a[0], a[1], t, fa);
		Organization ob = organization(Organization.Kind.FACTION, b[0], b[1], t, fb);
		info(oa).axis = axis;
		info(oa).sign = -1;
		info(ob).axis = axis;
		info(ob).sign = 1;
		oa.axis = axis;
		oa.side = -1;
		ob.axis = axis;
		ob.side = 1;
		oa.influence = 30f + (float) r.nextDouble() * 20;
		ob.influence = 30f + (float) r.nextDouble() * 20;
		tie(oa.key, oa.name, ob.key, ob.name, Tie.Kind.RIVALRY, ways ? "how the village should change" : "whether to welcome outsiders", t + 0.3);
		OrgInfo militia = orgs.stream().filter(o -> o.org.kind == Organization.Kind.MILITIA).findFirst().orElse(null);
		if (militia != null && !ways) {
			tie(militia.org.key, militia.org.name, oa.key, oa.name, Tie.Kind.ALLIANCE, "keeping the village safe", t + 0.4);
		}
	}

	// ------------------------------------------------------------------ politics: laws, feuds, schisms, reform

	private void politics(double ys, double ye) {
		double t = ys + r.nextDouble() * (ye - ys) * 0.9;
		if (t >= N - 0.01) {
			return;
		}
		settle(t);
		if (leaderAt(t) != null && r.nextDouble() < 0.1) {
			List<Governance.Law> options = new ArrayList<>(tpl.laws);
			if (s.governance.type == GovernmentType.THEOCRACY) {
				Governance.Law holy = new Governance.Law();
				holy.name = "Holy Days";
				holy.text = "No work or trade on holy days.";
				options.add(holy);
			}
			options.removeIf(l -> hasLaw(l.name));
			if (!options.isEmpty() && s.governance.laws.size() < 9) {
				Governance.Law l = pick(options);
				law(t, l.name, l.text, null);
			}
		}
		// a law repealed by a later leader
		if (leaderAt(t) != null && s.governance.laws.size() >= 3 && r.nextDouble() < 0.03) {
			List<Governance.Law> active = s.governance.laws.stream().filter(l -> l.repealed == null && l.by != null && !leader.key.equals(l.by.id)
					&& parse(l.enacted) < t - 4).toList();
			if (!active.isEmpty()) {
				Governance.Law l = pick(active);
				l.repealed = fmt(t);
				event(t, HistoricalEvent.Kind.LAW, leader.name + " repealed " + l.name + ".").people.add(leader.ref());
			}
		}
		// family feuds
		long feuds = s.ties.stream().filter(x -> x.kind == Tie.Kind.FEUD).count();
		if (feuds < 2 && t - F > 8 && r.nextDouble() < 0.06) {
			feud(t);
		}
		for (Object[] peace : new ArrayList<>(pendingPeace)) {
			double when = (Double) peace[0];
			if (when < ye && when < N - 0.01) {
				Tie tie = (Tie) peace[1];
				s.ties.remove(tie);
				pendingPeace.remove(peace);
				event(when, HistoricalEvent.Kind.RECONCILIATION, "The " + tie.aName + " and " + tie.bName + " families made peace.").text =
						pick(List.of("They shared bread at the " + pick(List.of("harvest feast", "founding feast", "midwinter fire")) + ".",
								"The elders brought them together.", "A partnership between the two families ended it."));
			}
		}
		// a schism
		Faith main = s.mainFaith();
		if (main != null && s.faiths.size() == 1 && t - F > 60 && r.nextDouble() < 0.04) {
			schism(main, t);
		}
		// reform or revolution when people lose faith in their leaders
		if (!reformed && t - F > 40 && (legitimacy < 28 ? r.nextDouble() < 0.35 : r.nextDouble() < 0.012)) {
			reform(t);
		}
	}

	private void feud(double t) {
		Map<String, List<P>> families = new LinkedHashMap<>();
		for (P p : adultsAt(t)) {
			if (!p.family.isEmpty()) {
				families.computeIfAbsent(p.family, k -> new ArrayList<>()).add(p);
			}
		}
		List<String> names = new ArrayList<>(families.keySet());
		names.removeIf(n -> s.ties.stream().anyMatch(x -> x.kind == Tie.Kind.FEUD && (x.a.equals(Tie.family(n)) || x.b.equals(Tie.family(n)))));
		if (names.size() < 2) {
			return;
		}
		String a = names.remove(r.nextInt(names.size()));
		String b = names.remove(r.nextInt(names.size()));
		String cause = pick(List.of("a disputed boundary stone", "a broken promise of partnership", "a stolen pig", "an insult at the harvest feast",
				"the blame for a fire", "water from a shared ditch"));
		Tie tie = tie(Tie.family(a), a, Tie.family(b), b, Tie.Kind.FEUD, cause, t);
		HistoricalEvent e = event(t, HistoricalEvent.Kind.FEUD, "A feud began between the " + a + " and " + b + " families over " + cause + ".");
		P headA = best(families.get(a), p -> p.age(t));
		P headB = best(families.get(b), p -> p.age(t));
		e.people.add(headA.ref());
		e.people.add(headB.ref());
		if (r.nextDouble() < 0.45) {
			pendingPeace.add(new Object[]{t + 8 + r.nextDouble() * 24, tie});
		}
	}

	private void schism(Faith main, double t) {
		P founder = best(adultsAt(t), p -> p.axis("curiosity") + (p.traits.contains("pious") ? 0.3 : 0) + r.nextDouble() * 0.3);
		if (founder == null) {
			return;
		}
		Faith template = null;
		for (Faith f : tpl.faiths) {
			if (!f.name.equals(main.name)) {
				template = f;
				break;
			}
		}
		float share = 0.15f + (float) r.nextDouble() * 0.2f;
		Faith split;
		if (template != null) {
			split = faith(template, "faith-" + (++keys), t, founder, share);
		} else {
			split = faith(main, "faith-" + (++keys), t, founder, share);
			split.name = "The Reformed " + lowerThe(main.name).replaceFirst("^the ", "");
			split.description = "A newer teaching of " + main.name + ": " + (main.description != null ? main.description.toLowerCase() : "");
		}
		split.splitFrom = main.key;
		main.share = 1f - share;
		faithHeads.put(split.key, founder);
		HistoricalEvent e = event(t, HistoricalEvent.Kind.SCHISM, founder.name + " began to teach " + split.name + ", and some of the village followed.");
		e.text = "The followers of " + main.name + " called it a betrayal of the founders.";
		e.people.add(founder.ref());
		past(founder, t, "Began to teach " + split.name + ".");
		tie(main.key, main.name, split.key, split.name, Tie.Kind.RIVALRY, "the true teaching", t);
	}

	private void reform(double t) {
		Governance g = s.governance;
		settle(t);
		if (leader != null) {
			t = Math.max(t, leaderFrom + 0.01);
		}
		if (t >= N - 0.01) {
			return;
		}
		GovernmentType old = g.type;
		GovernmentType next = pickGovernment(old);
		reformed = true;
		boolean revolt = legitimacy < 28;
		P old_leader = leader;
		endTerm(t, revolt ? "overthrown in the uprising" : "lost office in the reform");
		HistoricalEvent e = event(t, revolt ? HistoricalEvent.Kind.COUP : HistoricalEvent.Kind.REFORM,
				"The " + old.displayName().toLowerCase() + " gave way to " + aOrAn(next.displayName().toLowerCase()) + ".");
		e.text = revolt ? "Years of hardship turned the village against its leaders." : "After long debate the village chose a new way to govern itself.";
		if (old_leader != null) {
			e.people.add(old_leader.ref());
		}
		g.type = next;
		g.leaderTitle = tpl.leaderTitle(next);
		g.councilName = councilName(next);
		g.termYears = next == GovernmentType.ELECTED_MAYOR ? 2 + r.nextInt(3) : 0;
		nextElection = Double.NaN;
		legitimacy = 55f;
		appoint(t + 0.02, null, false);
	}

	// ------------------------------------------------------------------ the present

	private void finish() {
		double now = N - 0.001;
		Governance g = s.governance;
		if (leader != null && !leader.livingNow()) {
			P old = leader;
			endTerm(old.end, old.dead ? "died" : "moved away");
			appoint(now - 0.002, old, false);
		}
		if (leader == null && !adultsAt(now).isEmpty()) {
			appoint(now - 0.002, null, g.terms.isEmpty());
		}
		g.leader = leader != null ? leader.ref() : null;
		if (g.type == GovernmentType.ELECTED_MAYOR && !Double.isNaN(nextElection)) {
			double next = nextElection;
			while (next < N) {
				next += Math.max(1, g.termYears) * 4.0;
			}
			g.nextElection = fmt(next);
		}
		g.legitimacy = round100(legitimacy);
		council(now);
		policies();

		for (Faith f : s.faiths) {
			P head = faithHeads.get(f.key);
			f.head = head != null && head.livingNow() ? head.ref() : null;
		}
		if (g.type == GovernmentType.THEOCRACY && leader != null && s.mainFaith() != null) {
			s.mainFaith().head = leader.ref();
		}
		for (OrgInfo o : orgs) {
			members(o, now);
		}
		for (PlaceInfo pi : places) {
			keeper(pi, now);
		}
		// the places are shared out: no one keeps several while others keep none
		List<P> able = new ArrayList<>(adultsAt(now));
		able.sort(Comparator.comparingDouble((P p) -> -(p.axis("diligence") + p.axis("warmth") * 0.5)));
		akru.villagers.village.society.Posts.spread(s, able.stream().map(P::ref).toList(), Integer.MAX_VALUE);
		issues(now);
		people(now);
		s.events.sort(Comparator.comparingDouble((HistoricalEvent e) -> parse(e.date)).thenComparingInt(e -> e.kind == HistoricalEvent.Kind.FOUNDING ? 0 : 1));
		s.festivals.sort(Comparator.comparingInt((Festival f) -> f.season() == null ? 9 : f.season().ordinal()).thenComparingInt(Festival::day));
	}

	private void council(double now) {
		Governance g = s.governance;
		List<P> adults = adultsAt(now);
		List<P> chosen = new ArrayList<>();
		switch (g.type) {
			case ELDER_COUNCIL -> adults.stream().sorted(Comparator.comparingDouble((P p) -> -p.age(now))).limit(5).forEach(chosen::add);
			case GUILD_OLIGARCHY -> orgs.stream().filter(o -> o.org.kind == Organization.Kind.GUILD).map(o -> guildLeaderAt(o, now))
					.filter(p -> p != null).forEach(chosen::add);
			case THEOCRACY -> adults.stream().filter(p -> p.traits.contains("pious") || "minecraft:cleric".equals(p.profession)).limit(4).forEach(chosen::add);
			case STRONGMAN -> adults.stream().sorted(Comparator.comparingDouble((P p) -> -p.axis("boldness"))).limit(3).forEach(chosen::add);
			case HEREDITARY_CHIEF -> adults.stream().sorted(Comparator.comparingDouble((P p) -> -Succession.respect(candidate(p, now)))).limit(3).forEach(chosen::add);
			default -> adults.stream().sorted(Comparator.comparingDouble((P p) -> -Succession.respect(candidate(p, now)))).limit(4).forEach(chosen::add);
		}
		if (leader != null && !chosen.contains(leader)) {
			chosen.add(0, leader);
		}
		g.council.clear();
		for (P p : chosen) {
			if (!g.council.contains(p.ref())) {
				g.council.add(p.ref());
			}
		}
	}

	private void policies() {
		Customs c = s.customs;
		Governance g = s.governance;
		g.setPolicy(Governance.Policy.TAXES, 30 + c.value(CultureValue.WEALTH) * 20 + c.value(CultureValue.COMMUNITY) * 15 + (famine ? 15 : 0));
		g.setPolicy(Governance.Policy.TRADE, 50 + c.trade * 40);
		g.setPolicy(Governance.Policy.DEFENCE, 25 + c.value(CultureValue.MARTIAL) * 40 + Math.min(3, raidsSeen) * 10);
		g.setPolicy(Governance.Policy.FESTIVALS, 25 + c.value(CultureValue.COMMUNITY) * 30 + c.value(CultureValue.PIETY) * 20);
		g.setPolicy(Governance.Policy.BUILDING, 35 + Math.min(40, people.stream().filter(P::livingNow).count() * 3));
		g.setPolicy(Governance.Policy.OUTSIDERS, 50 + c.outsiders * 40);
		for (String k : new ArrayList<>(g.policies.keySet())) {
			g.policies.put(k, (float) Math.round(g.policies.get(k)));
		}
		if (g.type == GovernmentType.STRONGMAN) {
			g.setPolicy(Governance.Policy.DEFENCE, g.policy(Governance.Policy.DEFENCE) + 15);
		}
		if (g.type == GovernmentType.THEOCRACY) {
			g.setPolicy(Governance.Policy.FESTIVALS, g.policy(Governance.Policy.FESTIVALS) + 15);
		}
	}

	private void members(OrgInfo o, double now) {
		Organization org = o.org;
		List<P> adults = adultsAt(now);
		List<P> members = new ArrayList<>();
		P lead = null;
		switch (org.kind) {
			case GUILD -> {
				for (P p : adults) {
					if (p.profession != null && org.craft != null && org.craft.equals(in.professionSkills().get(p.profession))) {
						members.add(p);
					}
				}
				lead = guildLeaderAt(o, now);
			}
			case MILITIA -> {
				adults.stream().filter(p -> p.age(now) < ELDER && p.axis("boldness") > -0.1)
						.sorted(Comparator.comparingDouble((P p) -> -p.axis("boldness"))).limit(Math.max(3, adults.size() / 4)).forEach(members::add);
				lead = best(members, p -> Succession.might(candidate(p, now)) + (p.traits.contains("brave") ? 0.3 : 0));
			}
			case FACTION -> {
				for (P p : adults) {
					if (o.axis != null && p.axis(o.axis) * o.sign > 0.2) {
						members.add(p);
					}
				}
				lead = best(members, p -> p.axis(o.axis) * o.sign + Succession.respect(candidate(p, now)) * 0.4);
			}
			case ORDER -> {
				for (P p : adults) {
					if (p.traits.contains("pious") || "minecraft:cleric".equals(p.profession) || (org.faith != null && faithHeads.get(org.faith) == p)) {
						members.add(p);
					}
				}
				lead = org.faith != null ? faithHeads.get(org.faith) : null;
				if (lead != null && !lead.livingNow()) {
					lead = best(members, p -> p.age(now));
				}
			}
			default -> {
				Random rr = new Random(org.key.hashCode() * 31L + in.seed());
				for (P p : adults) {
					if (p.axis("warmth") > -0.2 && rr.nextDouble() < 0.3) {
						members.add(p);
					}
				}
				P founder = org.founder == null ? null : byKey.get(org.founder.id);
				lead = founder != null && founder.livingNow() ? founder : best(members, p -> p.age(now));
			}
		}
		if (lead != null && !members.contains(lead)) {
			members.add(0, lead);
		}
		if (members.isEmpty() && org.kind != Organization.Kind.GUILD) {
			// nobody left who cares: it faded away
			if (org.dissolved == null) {
				org.dissolved = fmt(now - 0.001);
			}
		}
		if (org.kind == Organization.Kind.GUILD && members.size() < 2 && org.dissolved == null) {
			org.dissolved = fmt(now - 0.001);
			event(now - 0.001, HistoricalEvent.Kind.ORGANIZATION, org.name + " broke up: too few of the trade were left.");
		}
		org.members = new ArrayList<>();
		for (P p : members) {
			org.members.add(p.ref());
		}
		org.leader = lead != null ? lead.ref() : null;
		org.influence = round100(org.influence + members.size() * 2);
	}

	private void keeper(PlaceInfo pi, double now) {
		Establishment e = pi.place;
		if (!e.open() || e.kind == Establishment.Kind.WELL) {
			e.keeper = null;
			return;
		}
		List<P> adults = adultsAt(now);
		P founder = e.founder != null ? byKey.get(e.founder.id) : null;
		P keeper = null;
		switch (e.kind) {
			case SHRINE, TEMPLE -> {
				P head = e.faith != null ? faithHeads.get(e.faith) : null;
				keeper = head != null && head.livingNow() ? head : null;
			}
			case WATCHTOWER -> {
				Organization m = org(Organization.Kind.MILITIA);
				keeper = m != null && m.leader != null ? byKey.get(m.leader.id) : null;
			}
			case GUILD_HALL -> {
				Organization o = s.organization(e.organization);
				keeper = o != null && o.leader != null ? byKey.get(o.leader.id) : null;
			}
			case TOWN_HALL -> keeper = best(adults, p -> p == leader ? -1 : Succession.respect(candidate(p, now)) + p.axis("diligence"));
			case CEMETERY -> keeper = best(adults, p -> ("minecraft:cleric".equals(p.profession) ? 1 : 0) + p.age(now) / 28.0);
			default -> {
			}
		}
		if (keeper == null && founder != null && founder.livingNow() && founder.adultAt(now)) {
			keeper = founder;
		}
		if (keeper == null && founder != null) {
			// passed down the family
			Succession.Candidate heir = Succession.heir(founder.key, adults.stream().map(p -> candidate(p, now)).toList(), this::parentsOf);
			if (heir != null) {
				keeper = byKey.get(heir.id());
			}
		}
		if (keeper == null && pi.profession != null) {
			keeper = best(adults.stream().filter(p -> pi.profession.equals(p.profession)).toList(), p -> p.skillAt(now));
		}
		if (keeper == null && e.kind != Establishment.Kind.WORKSHOP) {
			keeper = best(adults, p -> p.axis("diligence") + p.axis("warmth") * 0.5);
		}
		if (keeper == null && e.kind == Establishment.Kind.WORKSHOP && founder != null && !founder.livingNow()) {
			e.status = Establishment.Status.CLOSED;
			e.closed = fmt(Math.max(founder.end, pi.founded) + 0.01);
		}
		e.keeper = keeper != null ? keeper.ref() : null;
	}

	private void issues(double now) {
		List<Issue> options = new ArrayList<>();
		List<OrgInfo> factions = orgs.stream().filter(o -> o.org.kind == Organization.Kind.FACTION && o.org.active()).toList();
		if (factions.size() == 2) {
			OrgInfo a = factions.get(0).sign < 0 ? factions.get(0) : factions.get(1);
			OrgInfo b = a == factions.get(0) ? factions.get(1) : factions.get(0);
			boolean ways = "curiosity".equals(a.axis);
			options.add(issue(ways ? "New ways in the fields" : "Newcomers",
					ways ? "Whether to plant the new crops and use the methods traders have brought." : "Whether newcomers may settle and work the common fields.",
					b.org.key, a.org.key, 55));
		}
		Organization militia = org(Organization.Kind.MILITIA);
		if (raidsSeen > 0 && militia != null) {
			Organization merchants = guild("trading");
			OrgInfo payer = merchants != null ? info(merchants) : orgs.stream().filter(o -> o.org.kind == Organization.Kind.GUILD).findFirst().orElse(null);
			options.add(issue("A palisade", "Whether to raise a wooden wall around the village, and who pays for the timber.",
					militia.key, payer != null ? payer.org.key : null, 45 + raidsSeen * 8));
		}
		if (hasLaw("The Granary Tithe")) {
			Organization growers = guild("farming");
			options.add(issue("The granary tithe", "Whether a tenth of the harvest is still too much now the stores are full.",
					growers != null ? growers.key : null, null, 35));
		}
		Faith main = s.mainFaith();
		if (s.faiths.size() > 1 && main != null) {
			Faith other = s.faiths.stream().filter(f -> f != main).findFirst().orElse(null);
			if (other != null) {
				options.add(issue("The new teaching", "Whether followers of " + other.name + " may keep their own holy days at the shrine.", other.key, main.key, 60));
			}
		}
		if (s.governance.type == GovernmentType.HEREDITARY_CHIEF && leader != null && leader.age(now) > ELDER) {
			options.add(issue("The succession", "Who will follow " + leader.name + ", now the Chief is growing old.", null, null, 50));
		}
		if (s.governance.type == GovernmentType.ELECTED_MAYOR && s.governance.nextElection != null) {
			options.add(issue("The coming election", "The village is already arguing about who should be " + s.governance.title() + " after "
					+ s.governance.nextElection + ".", null, null, 30));
		}
		if (place(Establishment.Kind.TAVERN) != null && s.customs.value(CultureValue.PIETY) > 0.6) {
			Organization order = org(Organization.Kind.ORDER);
			options.add(issue("The tavern on holy days", "Whether the tavern should close its doors on holy days.", order != null ? order.key : null, null, 30));
		}
		if (options.isEmpty()) {
			options.add(issue("Mending the road", "Who should give their time to mend the road to the fields before winter.", null, null, 20));
		}
		while (options.size() > 3) {
			options.remove(r.nextInt(options.size()));
		}
		s.issues.addAll(options);
	}

	private Issue issue(String title, String text, @Nullable String supporter, @Nullable String opponent, float heat) {
		Issue i = new Issue();
		i.title = title;
		i.text = text;
		i.since = fmt(Math.max(F, N - 1 - r.nextDouble() * 6));
		if (supporter != null) {
			i.supporters.add(supporter);
		}
		if (opponent != null) {
			i.opponents.add(opponent);
		}
		i.heat = round100(heat + (float) r.nextGaussian() * 8);
		return i;
	}

	/** What the living carry from all this: their faith, what they know, and their own part in it. */
	private void people(double now) {
		Faith main = s.mainFaith();
		List<Faith> others = s.faiths.stream().filter(f -> f != main).toList();
		for (P p : people) {
			if (main == null) {
				break;
			}
			Faith f = main;
			for (Faith other : others) {
				double started = parse(other.founded);
				boolean couldJoin = p.age(started) >= ADULT || p.birth > started;
				P head = faithHeads.get(other.key);
				boolean child = head != null && p.parents.contains(head.key);
				if (p.aliveAt(Math.max(started, p.birth)) && (child || (couldJoin && p.axis("curiosity") > 0.25 && new Random(p.key.hashCode()).nextDouble() < other.share * 2))) {
					f = other;
				}
			}
			for (Faith other : s.faiths) {
				if (faithHeads.get(other.key) == p || (other.founder != null && other.founder.is(p.key))) {
					f = other; // heads and founders keep the faith they lead
				}
			}
			p.person.faith = f.key;
		}
		// the living know some of the village's story
		List<HistoricalEvent> notable = s.events.stream().filter(e -> switch (e.kind) {
			case FOUNDING, SCHISM, COUP, REFORM, FIRE, FAMINE, FEUD -> true;
			default -> false;
		}).toList();
		for (P p : people) {
			if (!p.livingNow() || p.age(now) < 4) {
				continue;
			}
			Scenario.Person person = p.person;
			if (person.knowledge == null) {
				person.knowledge = new ArrayList<>();
			}
			Faith f = s.faith(person.faith);
			if (f != null && !f.tenets.isEmpty()) {
				fact(person, "lore:faith:" + f.key, f.name + " teaches: " + f.tenets.get(0), Math.max(parse(f.founded), p.birth + 4), null);
			}
			int told = 0;
			for (int i = notable.size() - 1; i >= 0 && told < 3; i--) {
				HistoricalEvent e = notable.get(i);
				double t = parse(e.date);
				boolean sawIt = t >= p.birth + 4;
				fact(person, "lore:event:" + e.date + ":" + e.kind.name().toLowerCase(), e.title, sawIt ? t : p.birth + 4, sawIt ? null : "the elders");
				told++;
			}
			for (Festival fe : s.festivals) {
				if (fe.origin != null && (fe.kind == Festival.Kind.REMEMBRANCE || fe.kind == Festival.Kind.FOUNDING)) {
					fact(person, "lore:festival:" + fe.key, fe.name + ": " + fe.origin, Math.max(parse(fe.since), p.birth + 4), null);
				}
			}
			if (leader == p) {
				if (person.memories == null) {
					person.memories = new ArrayList<>();
				}
				Scenario.MemoryEntry m = new Scenario.MemoryEntry();
				m.type = "PROMOTED";
				m.date = s.governance.since;
				m.text = "Became " + s.governance.title() + " of " + in.village();
				person.memories.add(m);
			}
		}
		// feuds: the families still at odds don't think much of each other
		for (Tie tie : s.ties) {
			if (tie.kind != Tie.Kind.FEUD) {
				continue;
			}
			String fa = tie.a.substring(7);
			String fb = tie.b.substring(7);
			for (P p : people) {
				if (!p.livingNow() || p.person.relationships == null) {
					continue;
				}
				String other = p.family.equals(fa) ? fb : p.family.equals(fb) ? fa : null;
				if (other == null) {
					continue;
				}
				for (Scenario.Relation rel : p.person.relationships) {
					P them = byKey.get(rel.to);
					if (them != null && them.family.equals(other)) {
						rel.affinity = Math.max(-100f, rel.affinity - 25f);
						rel.trust = Math.max(0f, rel.trust - 20f);
					}
				}
			}
		}
		for (P p : people) {
			if (p.person.past != null && p.person.past.size() > 1) {
				p.person.past.sort(Comparator.comparingDouble(line -> {
					int sp = line.indexOf(' ');
					double t = parse(sp > 0 ? line.substring(0, sp) : line);
					return Double.isNaN(t) ? 0 : t;
				}));
			}
		}
	}

	private void fact(Scenario.Person person, String key, String text, double when, @Nullable String heardFrom) {
		for (Scenario.FactEntry f : person.knowledge) {
			if (key.equals(f.key)) {
				return;
			}
		}
		Scenario.FactEntry f = new Scenario.FactEntry();
		f.kind = "LORE";
		f.key = key;
		f.text = text;
		f.date = fmt(Math.min(when, N - 0.001));
		f.heardFrom = heardFrom;
		person.knowledge.add(f);
	}

	// ------------------------------------------------------------------ building blocks

	private HistoricalEvent event(double t, HistoricalEvent.Kind kind, String title) {
		HistoricalEvent e = new HistoricalEvent(fmt(Math.min(t, N - 0.001)), kind, title);
		s.events.add(e);
		return e;
	}

	private Establishment place(Establishment.Kind kind, String name, String description, double t, @Nullable P founder, @Nullable String profession,
			boolean announce) {
		Establishment e = new Establishment();
		e.key = "place-" + (++keys);
		e.kind = kind;
		e.name = name;
		e.description = description;
		e.founded = fmt(Math.min(t, N - 0.001));
		e.founder = founder != null ? founder.ref() : null;
		e.keeper = e.founder;
		s.establishments.add(e);
		places.add(new PlaceInfo(e, t, profession));
		if (announce) {
			HistoricalEvent ev = event(t, HistoricalEvent.Kind.CONSTRUCTION, founder != null && kind != Establishment.Kind.WATCHTOWER && kind != Establishment.Kind.GRANARY
					? founder.name + " opened " + name + "." : name + " was built.");
			if (founder != null) {
				ev.people.add(founder.ref());
				past(founder, t, (kind == Establishment.Kind.WATCHTOWER || kind == Establishment.Kind.GRANARY ? "Helped build " : "Opened ") + name + ".");
			}
		}
		return e;
	}

	@Nullable
	private Establishment place(Establishment.Kind kind) {
		for (Establishment e : s.establishments) {
			if (e.kind == kind) {
				return e;
			}
		}
		return null;
	}

	private Organization organization(Organization.Kind kind, String name, String purpose, double t, P founder) {
		Organization o = new Organization();
		o.key = "org-" + (++keys);
		o.kind = kind;
		o.name = name;
		o.purpose = purpose;
		o.founded = fmt(Math.min(t, N - 0.001));
		o.founder = founder.ref();
		o.leader = founder.ref();
		o.influence = 20f + (float) r.nextDouble() * 15;
		s.organizations.add(o);
		orgs.add(new OrgInfo(o, t));
		HistoricalEvent e = event(t, HistoricalEvent.Kind.ORGANIZATION, founder.name + " founded " + name + ".");
		e.people.add(founder.ref());
		past(founder, t, "Founded " + name + ".");
		return o;
	}

	private OrgInfo info(Organization o) {
		for (OrgInfo i : orgs) {
			if (i.org == o) {
				return i;
			}
		}
		throw new IllegalStateException("unknown organization " + o.name);
	}

	@Nullable
	private Organization org(Organization.Kind kind) {
		for (OrgInfo o : orgs) {
			if (o.org.kind == kind) {
				return o.org;
			}
		}
		return null;
	}

	@Nullable
	private Organization guild(String craft) {
		for (OrgInfo o : orgs) {
			if (o.org.kind == Organization.Kind.GUILD && craft.equals(o.org.craft)) {
				return o.org;
			}
		}
		return null;
	}

	@Nullable
	private P guildLeaderAt(OrgInfo o, double t) {
		return best(adultsAt(t).stream().filter(p -> p.profession != null && o.org.craft != null && o.org.craft.equals(in.professionSkills().get(p.profession))).toList(),
				p -> p.skillAt(t) + Math.min(p.age(t), 24) * 0.5);
	}

	private Festival festival(Festival.Kind kind, String name, String when, int days, String description, @Nullable String origin, double since) {
		Festival f = new Festival();
		f.key = "fest-" + (++keys);
		f.kind = kind;
		f.name = name;
		f.when = clampWhen(when);
		f.days = days;
		f.description = description;
		f.origin = origin;
		f.since = fmt(Math.min(since, N - 0.001));
		s.festivals.add(f);
		if (kind != Festival.Kind.FOUNDING) {
			event(Math.min(since, N - 0.002), HistoricalEvent.Kind.FESTIVAL, "The first " + name + " was held.").text = origin;
		}
		return f;
	}

	@Nullable
	private Festival festival(Festival.Kind kind) {
		for (Festival f : s.festivals) {
			if (f.kind == kind) {
				return f;
			}
		}
		return null;
	}

	private void law(double t, String name, String text, @Nullable String why) {
		if (hasLaw(name) || t >= N - 0.01) {
			return;
		}
		Governance.Law l = new Governance.Law();
		l.name = name;
		l.text = text;
		l.enacted = fmt(t);
		P by = leaderAt(t);
		l.by = by != null ? by.ref() : null;
		l.why = why;
		s.governance.laws.add(l);
		HistoricalEvent e = event(t, HistoricalEvent.Kind.LAW, (l.by != null ? l.by.name + " proclaimed " : "The village agreed ") + name + ": " + text);
		if (why != null) {
			e.text = "It came " + why + ".";
		}
		if (l.by != null) {
			e.people.add(l.by);
		}
	}

	private boolean hasLaw(String name) {
		return s.governance.laws.stream().anyMatch(l -> l.name.equals(name));
	}

	private Tie tie(String a, String aName, String b, String bName, Tie.Kind kind, String about, double t) {
		Tie tie = new Tie();
		tie.a = a;
		tie.aName = aName;
		tie.b = b;
		tie.bName = bName;
		tie.kind = kind;
		tie.about = about;
		tie.since = fmt(Math.min(t, N - 0.001));
		tie.strength = round100(40 + (float) r.nextDouble() * 40);
		s.ties.add(tie);
		return tie;
	}

	private void past(P p, double t, String text) {
		if (t >= N || p.person.past == null) {
			return;
		}
		p.person.past.add(fmt(t) + "  " + text);
	}

	private List<P> adultsAt(double t) {
		List<P> out = new ArrayList<>();
		for (P p : people) {
			if (p.adultAt(t)) {
				out.add(p);
			}
		}
		return out;
	}

	@Nullable
	private static P best(List<P> list, java.util.function.ToDoubleFunction<P> score) {
		P best = null;
		double bestScore = -Double.MAX_VALUE;
		for (P p : list) {
			double v = score.applyAsDouble(p);
			if (v > bestScore) {
				best = p;
				bestScore = v;
			}
		}
		return best;
	}

	private <T> T pick(List<T> options) {
		return options.get(r.nextInt(options.size()));
	}

	/** A short pause after a death before the next leader takes over (never past today). */
	private double gap(double t) {
		return Math.max(0.0005, Math.min(0.02, (N - t) / 2));
	}

	private String fmt(double t) {
		return date(t).format();
	}

	private CalendarDate date(double t) {
		return HistoryGenerator.instant(t, in.seasonLength()).toDate(in.startingYear());
	}

	private double parse(@Nullable String date) {
		if (date == null) {
			return Double.NaN;
		}
		try {
			return CalendarInstant.of(CalendarDate.parse(date), in.startingYear(), in.seasonLength()).asSeasons();
		} catch (RuntimeException e) {
			return Double.NaN;
		}
	}

	private String clampWhen(String when) {
		Festival probe = new Festival();
		probe.when = when;
		if (!probe.valid()) {
			return "Sp1";
		}
		return probe.season().code() + Math.min(probe.day(), in.seasonLength());
	}

	@Nullable
	private static HistoricalEvent.Kind kind(String id) {
		try {
			return HistoricalEvent.Kind.valueOf(id.trim().toUpperCase().replace(' ', '_'));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String join(List<String> parts) {
		if (parts.size() <= 1) {
			return parts.isEmpty() ? "" : parts.get(0);
		}
		return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
	}

	private static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static String lowerThe(String name) {
		return name.startsWith("The ") ? "the " + name.substring(4) : name;
	}

	private static String aOrAn(String s) {
		return ("aeiou".indexOf(Character.toLowerCase(s.charAt(0))) >= 0 ? "an " : "a ") + s;
	}

	private static float round(float v) {
		return Math.round(Math.max(0f, Math.min(1f, v)) * 100) / 100f;
	}

	private static float round100(float v) {
		return Math.round(Math.max(0f, Math.min(100f, v)));
	}

	private static float clamp1(float v) {
		return Math.round(Math.max(-1f, Math.min(1f, v)) * 100) / 100f;
	}
}
