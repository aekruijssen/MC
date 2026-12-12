package akru.villagers.village;

import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.core.calendar.Season;
import akru.villagers.state.Scenario;
import akru.villagers.state.ScenarioExporter;
import akru.villagers.state.SocietyGenerator;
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
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * A village's society, day to day: every village gets one when first recorded, and then holidays
 * are celebrated, elections held, groups gain and lose members, guilds and a militia form when they
 * should, newcomers take up the faith, vacant posts are filled, leaders make laws, and a government
 * that loses its people's trust can fall.
 */
public final class SocietyLife {
	/** Days after an attack in which a militia may still form because of it. */
	static final int MILITIA_AFTER_ATTACK_DAYS = 30;

	private SocietyLife() {
	}

	// ------------------------------------------------------------------ giving villages a society

	/** Make sure every village with people has a society (when enabled). */
	public static void ensureAll(WorldData data) {
		if (!VillagersConfig.get().villageSocieties) {
			return;
		}
		for (Village v : data.villages()) {
			if (v.society == null) {
				found(data, v);
			}
		}
	}

	/** A society for a village seen for the first time: its culture's ways, a faith, a leader. No invented past. */
	@Nullable
	public static Society found(WorldData data, Village v) {
		List<VillagerProfile> members = living(data, v);
		if (members.isEmpty()) {
			return null;
		}
		CalendarInstant now = data.calendar.now();
		Culture culture = CultureRegistry.get(v.cultureId);
		Scenario.ScenarioVillage sv = new Scenario.ScenarioVillage();
		sv.name = v.name;
		for (VillagerProfile p : members) {
			sv.people.add(ScenarioExporter.person(p));
		}
		Map<String, String> skills = new LinkedHashMap<>();
		ProfessionSkills.all().forEach((prof, skill) -> skills.put(prof, skill.id()));
		double t = now.asSeasons();
		Society s = SocietyGenerator.populate(sv, new SocietyGenerator.Input(v.name, culture.society(), t - 0.001, t,
				VillagersConfig.get().startingYear, now.seasonLength(), skills, v.id * 7919L + now.seasonIndex(), true));
		v.society = s;
		for (Scenario.Person person : sv.people) {
			VillagerProfile p = data.profile(UUID.fromString(person.key));
			if (p != null) {
				p.faith = person.faith;
			}
		}
		String today = date(now);
		if (s.governance.leader != null) {
			VillagerProfile leader = profile(data, s.governance.leader);
			if (leader != null) {
				leader.addHistory(today + "  Recognised as " + s.governance.title() + " of " + v.name + ".");
			}
		}
		v.addChronicle(today + "  The ways of " + v.name + " were first written down: " + s.governance.type.displayName().toLowerCase()
				+ (s.governance.leader != null ? " under " + s.governance.leader.name : "") + ", following " + (s.mainFaith() != null ? s.mainFaith().name : "no faith") + ".");
		data.markDirty();
		return s;
	}

	// ------------------------------------------------------------------ each day

	/** Called once per in-game day. */
	public static void daily(WorldData data) {
		if (!VillagersConfig.get().villageSocieties) {
			return;
		}
		CalendarInstant now = data.calendar.now();
		for (Village v : data.villages()) {
			if (v.society == null && found(data, v) == null) {
				continue;
			}
			live(data, v, now, new Random(v.id * 31L + now.seasonIndex() * 1000L + now.day()));
		}
		data.markDirty();
	}

	static void live(WorldData data, Village v, CalendarInstant now, Random random) {
		Society s = v.society;
		String today = date(now);
		List<VillagerProfile> members = living(data, v);
		List<VillagerProfile> adults = SocietyUpkeep.adults(data, v, now);
		List<String> lines = new ArrayList<>();

		faith(s, members, data);
		leadership(data, v, s, adults, now, today, random, lines);
		festivals(data, v, s, members, now, today, lines);
		legitimacy(s, members);
		groups(data, s, adults, now, today, random, lines);
		posts(data, s, adults, now, lines);
		if (now.season() == Season.SPRING && now.day() == 1) {
			yearly(data, v, s, adults, now, today, random, lines);
		}
		if (now.day() == 15) {
			intrigue(data, s, adults, today, random, lines);
		}
		for (String line : lines) {
			v.addChronicle(today + "  " + line);
		}
	}

	/** Mid-season: plots against an uneasy leader, rivalries hardening, feuds flaring. */
	static void intrigue(WorldData data, Society s, List<VillagerProfile> adults, String today, Random random, List<String> lines) {
		List<akru.villagers.village.society.Intrigue.Plotter> people = new ArrayList<>();
		for (VillagerProfile p : adults) {
			if (p.hasMind()) {
				people.add(new akru.villagers.village.society.Intrigue.Plotter(SocietyUpkeep.ref(p), p.personality.get(Axis.BOLDNESS),
						p.familyName == null ? "" : p.familyName));
			}
		}
		VillagerProfile leader = s.governance.leader == null ? null : profile(data, s.governance.leader);
		for (var h : akru.villagers.village.society.Intrigue.season(s, people, leader == null ? null : leader.familyName, random, today)) {
			lines.add(h.line());
			event(s, today, h.kind(), h.line(), null);
		}
	}

	/** Newcomers and the newborn take up a faith: their parents', else the village's. */
	static void faith(Society s, List<VillagerProfile> members, WorldData data) {
		Faith main = s.mainFaith();
		for (VillagerProfile p : members) {
			if (p.faith != null && s.faith(p.faith) != null) {
				continue;
			}
			String faith = null;
			for (UUID parent : p.parents) {
				VillagerProfile pp = data.profile(parent);
				if (pp != null && pp.faith != null && s.faith(pp.faith) != null) {
					faith = pp.faith;
					break;
				}
			}
			p.faith = faith != null ? faith : main != null ? main.key : null;
		}
	}

	private static void leadership(WorldData data, Village v, Society s, List<VillagerProfile> adults, CalendarInstant now, String today,
			Random random, List<String> lines) {
		Governance g = s.governance;
		VillagerProfile leader = g.leader == null ? null : profile(data, g.leader);
		if (akru.villagers.player.Citizenship.isPlayer(g.leader)) {
			// a citizen in office keeps it while they belong to the village
			java.util.UUID player = akru.villagers.player.Citizenship.player(g.leader);
			if (player == null || !v.players.citizens.containsKey(player.toString())) {
				lines.addAll(s.vacate(g.leader.id, today, "gave up their citizenship"));
			}
		} else if (g.leader != null && (leader == null || !leader.isAlive() || leader.villageId != v.id)) {
			lines.addAll(s.vacate(g.leader.id, today, leader != null && leader.isAlive() ? "left the village" : "died"));
			leader = null;
		}
		if (g.leader == null && !adults.isEmpty()) {
			VillagerProfile next = g.type == GovernmentType.ELECTED_MAYOR ? election(s, adults, null, now, random).leader : chosen(data, s, adults, now, random);
			if (next != null) {
				install(s, next, today);
				lines.add(next.displayName() + " became " + g.title() + (g.type == GovernmentType.ELECTED_MAYOR ? " by election." : "."));
				next.addHistory(today + "  Became " + g.title() + " of " + v.name + ".");
				if (g.type == GovernmentType.ELECTED_MAYOR) {
					g.nextElection = date(now.plusSeasons(Math.max(1, g.termYears) * 4.0));
				}
			}
			return;
		}
		if (g.type == GovernmentType.ELECTED_MAYOR) {
			if (g.nextElection == null) {
				g.nextElection = date(now.plusSeasons(Math.max(1, g.termYears) * 4.0));
			} else if (!after(parse(g.nextElection, now), now)) {
				holdElection(data, v, s, adults, now, today, random, lines);
			}
		}
	}

	/** Election day: the votes of the village's adults and its citizens are counted. */
	public static void holdElection(WorldData data, Village v, Society s, List<VillagerProfile> adults, CalendarInstant now, String today,
			Random random, List<String> lines) {
		Governance g = s.governance;
		Ref was = g.leader;
		VillagerProfile leader = was == null ? null : profile(data, was);
		akru.villagers.player.CivicLife.Held h = akru.villagers.player.CivicLife.hold(data, v, adults, now, random);
		g.nextElection = date(now.plusSeasons(Math.max(1, g.termYears) * 4.0));
		if (h.winner() == null) {
			return;
		}
		String text = akru.villagers.player.CivicLife.result(h, g.title(), was);
		VillagerProfile winner = profile(data, h.winner());
		if (was != null && h.winner().id != null && h.winner().id.equals(was.id)) {
			g.legitimacy = Math.min(90f, g.legitimacy + 8f);
			lines.add(text);
			event(s, today, HistoricalEvent.Kind.ELECTION, text, winner);
		} else {
			Governance.Term t = g.currentTerm();
			if (t != null) {
				t.to = today;
				t.ended = "lost the election to " + h.winner().name;
			}
			if (leader != null) {
				leader.addHistory(today + "  Lost the election to " + h.winner().name + ".");
			}
			install(s, h.winner(), today);
			g.legitimacy = 60f + random.nextFloat() * 15f;
			lines.add(text);
			event(s, today, HistoricalEvent.Kind.ELECTION, text, winner);
			if (winner != null) {
				winner.addHistory(today + "  Elected " + g.title() + " of " + v.name + ".");
			}
		}
		v.players.office = new akru.villagers.player.Office();
		if (!v.players.citizens.isEmpty()) {
			v.players.announce = text;
		}
	}

	private record Result(@Nullable VillagerProfile leader, @Nullable VillagerProfile runnerUp) {
	}

	private static Result election(Society s, List<VillagerProfile> adults, @Nullable VillagerProfile incumbent, CalendarInstant now, Random random) {
		List<Succession.Candidate> cands = new ArrayList<>();
		Succession.Candidate inc = null;
		Map<String, VillagerProfile> byId = new LinkedHashMap<>();
		for (VillagerProfile p : adults) {
			Succession.Candidate c = SocietyUpkeep.candidate(s, p, now);
			cands.add(c);
			byId.put(c.id(), p);
			if (p == incumbent) {
				inc = c;
			}
		}
		Succession.Outcome o = Succession.elect(cands, inc, s.governance.legitimacy, random);
		return new Result(o.leader() == null ? null : byId.get(o.leader().id()), o.runnerUp() == null ? null : byId.get(o.runnerUp().id()));
	}

	@Nullable
	private static VillagerProfile chosen(WorldData data, Society s, List<VillagerProfile> adults, CalendarInstant now, Random random) {
		Governance.Term last = s.governance.terms.isEmpty() ? null : s.governance.terms.get(s.governance.terms.size() - 1);
		VillagerProfile previous = last == null || last.person == null ? null : profile(data, last.person);
		if (previous == null) {
			List<Succession.Candidate> cands = adults.stream().map(p -> SocietyUpkeep.candidate(s, p, now)).toList();
			Succession.Outcome o = Succession.choose(s.governance.type, cands, null, k -> List.of(), random);
			return o.leader() == null ? null : data.profile(UUID.fromString(o.leader().id()));
		}
		return SocietyUpkeep.successor(data, s, adults, previous, now, random);
	}

	private static void install(Society s, VillagerProfile p, String today) {
		install(s, SocietyUpkeep.ref(p), today);
	}

	private static void install(Society s, Ref person, String today) {
		Governance g = s.governance;
		Governance.Term t = new Governance.Term();
		t.person = person;
		t.title = g.title();
		t.type = g.type;
		t.from = today;
		g.terms.add(t);
		g.leader = person;
		g.since = today;
		if (g.council.stream().noneMatch(r -> r.is(person.id))) {
			g.council.add(0, person);
		}
	}

	/** The first day of a holiday: the village celebrates and remembers it. */
	private static void festivals(WorldData data, Village v, Society s, List<VillagerProfile> members, CalendarInstant now, String today,
			List<String> lines) {
		for (Festival f : s.festivals) {
			CalendarInstant start = f.thisYear(now);
			if (start == null || start.seasonIndex() != now.seasonIndex() || start.day() != now.day()) {
				continue;
			}
			lines.add(f.name + " was celebrated.");
			s.governance.legitimacy = Math.min(100f, s.governance.legitimacy + 1.5f + s.governance.policy(Governance.Policy.FESTIVALS) / 50f);
			for (VillagerProfile p : members) {
				if (p.hasMind()) {
					p.memories.add(Memories.of(MemoryType.CELEBRATED, null, "", now, "Celebrated " + f.name));
				}
			}
		}
	}

	/** Trust in the leaders follows how people feel. */
	static void legitimacy(Society s, List<VillagerProfile> members) {
		List<VillagerProfile> minds = members.stream().filter(VillagerProfile::hasMind).toList();
		if (minds.isEmpty()) {
			return;
		}
		float good = minds.stream().filter(p -> p.mood.isGood()).count() / (float) minds.size();
		float bad = minds.stream().filter(p -> p.mood.isBad()).count() / (float) minds.size();
		s.governance.legitimacy = driftLegitimacy(s.governance.legitimacy, good, bad);
	}

	/** One day's drift toward what the mood of the village supports. */
	public static float driftLegitimacy(float current, float goodShare, float badShare) {
		float target = 40f + 45f * goodShare - 40f * badShare;
		return Math.max(0f, Math.min(100f, current + (target - current) * 0.03f));
	}

	/** Groups gain and lose members; guilds form when a trade has enough hands; a militia after attacks. */
	private static void groups(WorldData data, Society s, List<VillagerProfile> adults, CalendarInstant now, String today, Random random,
			List<String> lines) {
		for (Organization o : s.organizations) {
			if (!o.active()) {
				continue;
			}
			o.members.removeIf(r -> {
				VillagerProfile p = profile(data, r);
				return p == null || !adults.contains(p);
			});
			for (VillagerProfile p : adults) {
				String id = p.profileId.toString();
				boolean member = o.members.stream().anyMatch(r -> r.is(id));
				boolean belongs = belongs(o, p, s);
				if (belongs && !member && (o.kind != Organization.Kind.MILITIA || o.members.size() < Math.max(3, adults.size() / 4))) {
					o.members.add(SocietyUpkeep.ref(p));
				} else if (!belongs && member && (o.kind == Organization.Kind.GUILD || o.kind == Organization.Kind.FACTION && leaning(o, p) < -0.1f)) {
					o.members.removeIf(r -> r.is(id));
				} else if (!member && o.kind == Organization.Kind.FACTION) {
					recruit(data, s, o, p, random.nextDouble(), lines);
				}
			}
			if (o.leader == null || o.members.stream().noneMatch(r -> r.equals(o.leader) || (o.leader.id != null && r.is(o.leader.id)))) {
				VillagerProfile best = null;
				double bestScore = -1e9;
				for (Ref r : o.members) {
					VillagerProfile p = profile(data, r);
					if (p == null) {
						continue;
					}
					double score = leadScore(o, p, s, now);
					if (score > bestScore) {
						best = p;
						bestScore = score;
					}
				}
				Ref before = o.leader;
				o.leader = best == null ? null : SocietyUpkeep.ref(best);
				if (best != null && (before == null || !before.is(best.profileId.toString()))) {
					lines.add(best.displayName() + " now leads " + o.name + ".");
				}
			}
			if (o.kind == Organization.Kind.GUILD && o.members.size() < 2 && o.dissolved == null) {
				o.dissolved = today;
				lines.add(o.name + " broke up: too few of the trade were left.");
				event(s, today, HistoricalEvent.Kind.ORGANIZATION, o.name + " broke up.", null);
			}
		}
		// a trade with enough hands forms a guild
		Map<String, List<VillagerProfile>> byCraft = new LinkedHashMap<>();
		for (VillagerProfile p : adults) {
			Skill craft = ProfessionSkills.forProfession(p.profession);
			if (craft != null) {
				byCraft.computeIfAbsent(craft.id(), k -> new ArrayList<>()).add(p);
			}
		}
		for (Map.Entry<String, List<VillagerProfile>> e : byCraft.entrySet()) {
			boolean has = s.organizations.stream().anyMatch(o -> o.active() && o.kind == Organization.Kind.GUILD && e.getKey().equals(o.craft));
			if (!has && e.getValue().size() >= 3) {
				Skill skill = Skill.byId(e.getKey());
				VillagerProfile founder = best(e.getValue(), p -> skill == null ? 0 : p.skills.get(skill));
				Organization g = organization(s, Organization.Kind.GUILD, SocietyGenerator.GUILD_NAMES.getOrDefault(e.getKey(), e.getKey() + " guild"),
						"Sets the standards of the craft, trains apprentices and speaks for its members.", founder, today);
				g.craft = e.getKey();
				for (VillagerProfile p : e.getValue()) {
					if (p != founder) {
						g.members.add(SocietyUpkeep.ref(p));
					}
				}
				lines.add(founder.displayName() + " founded " + g.name + ".");
				founder.addHistory(today + "  Founded " + g.name + ".");
			}
		}
		// monsters killed someone lately and nobody stands guard: a militia forms
		boolean militia = s.organizations.stream().anyMatch(o -> o.active() && o.kind == Organization.Kind.MILITIA);
		if (!militia && s.lastAttack != null && daysSince(s.lastAttack, now) <= MILITIA_AFTER_ATTACK_DAYS) {
			List<VillagerProfile> bold = adults.stream().filter(p -> p.lifeStage(now).stage() != LifeStage.ELDER && p.personality.get(Axis.BOLDNESS) > 0f).toList();
			if (bold.size() >= 2) {
				VillagerProfile captain = best(bold, p -> p.personality.get(Axis.BOLDNESS) + (p.traits.contains(Trait.BRAVE) ? 0.5 : 0));
				Organization m = organization(s, Organization.Kind.MILITIA, "The Village Watch", "Keeps watch at night and stands between the village and harm.", captain, today);
				m.motto = "We watch so others sleep.";
				for (VillagerProfile p : bold) {
					if (p != captain && m.members.size() < Math.max(3, adults.size() / 4)) {
						m.members.add(SocietyUpkeep.ref(p));
					}
				}
				lines.add("After the attack, " + captain.displayName() + " gathered " + m.members.size() + " villagers into " + m.name + ".");
				captain.addHistory(today + "  Founded " + m.name + ".");
			}
		}
	}

	static boolean belongs(Organization o, VillagerProfile p, Society s) {
		return switch (o.kind) {
			case GUILD -> {
				Skill craft = ProfessionSkills.forProfession(p.profession);
				yield craft != null && craft.id().equals(o.craft);
			}
			case FACTION -> {
				Axis axis = axis(o.axis);
				yield axis != null && p.personality.get(axis) * o.side > 0.2f;
			}
			case ORDER -> (p.traits.contains(Trait.PIOUS) || "minecraft:cleric".equals(p.profession)) && (o.faith == null || o.faith.equals(p.faith));
			case MILITIA -> p.personality.get(Axis.BOLDNESS) > 0.3f;
			default -> false; // societies keep their members and don't recruit by rule
		};
	}

	/** Chance per day that a friend wins someone over to a faction they lean towards. */
	public static final double RECRUIT_CHANCE = 0.03;

	/**
	 * Factions recruit through friendship as well as conviction: someone who leans the faction's way,
	 * with a good friend inside it and not in its rival, may be won over.
	 *
	 * @param roll 0..1 random draw; they join if it's under {@link #RECRUIT_CHANCE}
	 * @return true if they joined
	 */
	public static boolean recruit(WorldData data, Society s, Organization o, VillagerProfile p, double roll, List<String> lines) {
		String id = p.profileId.toString();
		if (o.kind != Organization.Kind.FACTION || !o.active() || o.members.stream().anyMatch(r -> r.is(id)) || leaning(o, p) <= 0f
				|| roll >= RECRUIT_CHANCE) {
			return false;
		}
		VillagerProfile friend = friendIn(data, o, p);
		if (friend == null || inRivalFaction(s, o, id)) {
			return false;
		}
		o.members.add(SocietyUpkeep.ref(p));
		lines.add(p.displayName() + " joined " + o.name + ", won over by " + friend.displayName() + ".");
		return true;
	}

	/** How far a villager leans towards a faction's side (-1..1). */
	static float leaning(Organization o, VillagerProfile p) {
		Axis axis = axis(o.axis);
		return axis == null ? 0f : p.personality.get(axis) * o.side;
	}

	/** A good friend of theirs who's already a member, if any. */
	@Nullable
	static VillagerProfile friendIn(WorldData data, Organization o, VillagerProfile p) {
		for (Ref r : o.members) {
			VillagerProfile m = profile(data, r);
			if (m == null) {
				continue;
			}
			var rel = p.relationships.get(m.profileId);
			if (rel != null && rel.affinity > 40) {
				return m;
			}
		}
		return null;
	}

	private static boolean inRivalFaction(Society s, Organization o, String id) {
		return s.organizations.stream().anyMatch(x -> x != o && x.active() && x.kind == Organization.Kind.FACTION && o.axis != null
				&& o.axis.equals(x.axis) && x.members.stream().anyMatch(r -> r.is(id)));
	}

	private static double leadScore(Organization o, VillagerProfile p, Society s, CalendarInstant now) {
		Succession.Candidate c = SocietyUpkeep.candidate(s, p, now);
		return switch (o.kind) {
			case GUILD -> c.skill() + Math.min(c.age(), 24);
			case MILITIA -> Succession.might(c);
			case FACTION -> {
				Axis axis = axis(o.axis);
				yield (axis == null ? 0 : p.personality.get(axis) * o.side) + Succession.respect(c) * 0.4;
			}
			default -> Succession.respect(c);
		};
	}

	@Nullable
	private static Axis axis(@Nullable String name) {
		if (name == null) {
			return null;
		}
		try {
			return Axis.valueOf(name.toUpperCase());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Places without a keeper and faiths without a head find someone. */
	private static void posts(WorldData data, Society s, List<VillagerProfile> adults, CalendarInstant now, List<String> lines) {
		for (Faith f : s.faiths) {
			if (f.head != null) {
				continue;
			}
			List<VillagerProfile> followers = adults.stream().filter(p -> f.key.equals(p.faith)).toList();
			VillagerProfile head = best(followers, p -> ("minecraft:cleric".equals(p.profession) ? 2 : 0) + (p.traits.contains(Trait.PIOUS) ? 1 : 0)
					+ (now.asSeasons() - p.birth.asSeasons()) / 28.0);
			if (head != null) {
				f.head = SocietyUpkeep.ref(head);
				lines.add(head.displayName() + " became " + f.clergyTitle + " of " + f.name + ".");
			}
		}
		for (Establishment e : s.establishments) {
			if (!e.open() || e.keeper != null || e.kind.keeperTitle() == null || e.kind == Establishment.Kind.WORKSHOP) {
				continue;
			}
			VillagerProfile keeper;
			if ((e.kind == Establishment.Kind.SHRINE || e.kind == Establishment.Kind.TEMPLE) && e.faith != null) {
				Faith f = s.faith(e.faith);
				keeper = f == null || f.head == null ? null : profile(data, f.head);
			} else {
				String profession = keeperProfession(e.kind);
				// shared out: those who hold a post already are the last choice
				keeper = best(adults, p -> (profession != null && profession.equals(p.profession) ? 2 : 0) + p.personality.get(Axis.DILIGENCE)
						+ p.personality.get(Axis.WARMTH) * 0.5 - akru.villagers.village.society.Posts.PENALTY
						* akru.villagers.village.society.Posts.load(s, p.profileId.toString()));
			}
			if (keeper != null) {
				e.keeper = SocietyUpkeep.ref(keeper);
				lines.add(keeper.displayName() + " took charge of " + e.name + ".");
			}
		}
		// one who keeps too much hands a place on to someone with none, now and then
		List<VillagerProfile> ready = new ArrayList<>(adults);
		ready.sort(java.util.Comparator.comparingDouble((VillagerProfile p) -> -(p.personality.get(Axis.DILIGENCE) + p.personality.get(Axis.WARMTH) * 0.5)));
		for (var h : akru.villagers.village.society.Posts.spread(s, ready.stream().map(SocietyUpkeep::ref).toList(), 1)) {
			lines.add(h.from().name + " handed " + h.place().name + " over to " + h.to().name + ".");
		}
	}

	@Nullable
	private static String keeperProfession(Establishment.Kind kind) {
		return switch (kind) {
			case LIBRARY, SCHOOL -> "minecraft:librarian";
			case HEALER, CEMETERY -> "minecraft:cleric";
			case MILL -> "minecraft:farmer";
			case DOCK -> "minecraft:fisherman";
			default -> null;
		};
	}

	/** At the start of each year: laws, quarrels cooling, and whether the government keeps its people's trust. */
	private static void yearly(WorldData data, Village v, Society s, List<VillagerProfile> adults, CalendarInstant now, String today,
			Random random, List<String> lines) {
		Governance g = s.governance;
		SocietyTemplate tpl = CultureRegistry.get(v.cultureId).society();
		VillagerProfile leader = g.leader == null ? null : profile(data, g.leader);
		// a new law
		if (leader != null && random.nextDouble() < 0.25) {
			List<Governance.Law> options = new ArrayList<>(tpl.laws);
			options.removeIf(l -> g.laws.stream().anyMatch(x -> x.name.equals(l.name)));
			if (!options.isEmpty()) {
				Governance.Law l = options.get(random.nextInt(options.size()));
				Governance.Law law = new Governance.Law();
				law.name = l.name;
				law.text = l.text;
				law.enacted = today;
				law.by = SocietyUpkeep.ref(leader);
				g.laws.add(law);
				String text = leader.displayName() + " proclaimed " + law.name + ": " + law.text;
				lines.add(text);
				event(s, today, HistoricalEvent.Kind.LAW, text, leader);
			}
		}
		// old arguments cool off
		for (Issue i : new ArrayList<>(s.issues)) {
			i.heat = Math.max(0f, i.heat - 8f - random.nextFloat() * 8f);
			if (i.heat < 10f) {
				s.issues.remove(i);
				lines.add("The question of " + i.title.toLowerCase() + " was settled.");
			}
		}
		for (Tie t : new ArrayList<>(s.ties)) {
			if (t.kind == Tie.Kind.FEUD && random.nextDouble() < 0.2) {
				s.ties.remove(t);
				String text = "The " + t.aName + " and " + t.bName + " families made peace.";
				lines.add(text);
				event(s, today, HistoricalEvent.Kind.RECONCILIATION, text, null);
			}
		}
		// a government that has lost its people's trust falls
		boolean calmed = s.lastUpheaval == null || daysSince(s.lastUpheaval, now) > 3 * 4 * now.seasonLength();
		if (g.legitimacy < 20f && calmed && random.nextDouble() < 0.5) {
			upheaval(data, v, s, tpl, adults, now, today, random, lines);
		}
	}

	private static void upheaval(WorldData data, Village v, Society s, SocietyTemplate tpl, List<VillagerProfile> adults, CalendarInstant now,
			String today, Random random, List<String> lines) {
		Governance g = s.governance;
		GovernmentType old = g.type;
		double total = 0;
		for (GovernmentType t : GovernmentType.values()) {
			total += t == old ? 0 : Math.max(0.1, tpl.governmentWeight(t));
		}
		double roll = random.nextDouble() * total;
		GovernmentType next = old == GovernmentType.ELDER_COUNCIL ? GovernmentType.ELECTED_MAYOR : GovernmentType.ELDER_COUNCIL;
		for (GovernmentType t : GovernmentType.values()) {
			if (t == old) {
				continue;
			}
			roll -= Math.max(0.1, tpl.governmentWeight(t));
			if (roll <= 0) {
				next = t;
				break;
			}
		}
		Governance.Term term = g.currentTerm();
		if (term != null) {
			term.to = today;
			term.ended = "overthrown when the village lost faith in its leaders";
		}
		VillagerProfile fallen = g.leader == null ? null : profile(data, g.leader);
		if (fallen != null) {
			fallen.addHistory(today + "  Was overthrown.");
		}
		g.leader = null;
		g.type = next;
		g.leaderTitle = tpl.leaderTitle(next);
		g.nextElection = null;
		g.legitimacy = 55f;
		s.lastUpheaval = today;
		String text = "The " + old.displayName().toLowerCase() + " was overthrown; the village turned to " + next.displayName().toLowerCase() + ".";
		lines.add(text);
		event(s, today, HistoricalEvent.Kind.COUP, text, fallen);
		leadership(data, v, s, adults, now, today, random, lines);
	}

	// ------------------------------------------------------------------ holidays in a villager's day

	/** The holiday on today in {@code p}'s village, if any. */
	@Nullable
	public static Festival festivalToday(WorldData data, VillagerProfile p) {
		if (!VillagersConfig.get().villageSocieties) {
			return null;
		}
		Village v = data.village(p.villageId);
		if (v == null || v.society == null) {
			return null;
		}
		CalendarInstant now = data.calendar.now();
		for (Festival f : v.society.festivals) {
			if (f.isOn(now)) {
				return f;
			}
		}
		return null;
	}

	/** Celebrating lifts belonging and fulfilment; a holy day of one's own faith means more to the devout. */
	public static void celebrate(VillagerProfile p, Festival f, float hours) {
		if (hours <= 0) {
			return;
		}
		p.needs.add(Need.BELONGING, 10f * hours);
		p.needs.add(Need.FULFILMENT, 3f * hours);
		if (f.faith != null && f.faith.equals(p.faith)) {
			p.needs.add(Need.FULFILMENT, (p.traits.contains(Trait.PIOUS) ? 6f : 2f) * hours);
		}
	}

	// ------------------------------------------------------------------ helpers

	private static Organization organization(Society s, Organization.Kind kind, String name, String purpose, VillagerProfile founder, String today) {
		Organization o = new Organization();
		o.key = "org-live-" + UUID.randomUUID().toString().substring(0, 8);
		o.kind = kind;
		o.name = name;
		o.purpose = purpose;
		o.founded = today;
		o.founder = SocietyUpkeep.ref(founder);
		o.leader = SocietyUpkeep.ref(founder);
		o.members.add(SocietyUpkeep.ref(founder));
		o.influence = 25f;
		s.organizations.add(o);
		event(s, today, HistoricalEvent.Kind.ORGANIZATION, founder.displayName() + " founded " + name + ".", founder);
		return o;
	}

	public static void event(Society s, String today, HistoricalEvent.Kind kind, String title, @Nullable VillagerProfile who) {
		HistoricalEvent e = new HistoricalEvent(today, kind, title);
		if (who != null) {
			e.people.add(SocietyUpkeep.ref(who));
		}
		s.events.add(e);
	}

	public static List<VillagerProfile> living(WorldData data, Village v) {
		List<VillagerProfile> out = new ArrayList<>();
		for (UUID id : v.members) {
			VillagerProfile p = data.profile(id);
			if (p != null && p.isAlive()) {
				out.add(p);
			}
		}
		return out;
	}

	@Nullable
	public static VillagerProfile profile(WorldData data, @Nullable Ref r) {
		if (r == null || r.id == null) {
			return null;
		}
		try {
			return data.profile(UUID.fromString(r.id));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	@Nullable
	private static VillagerProfile best(List<VillagerProfile> list, java.util.function.ToDoubleFunction<VillagerProfile> score) {
		VillagerProfile best = null;
		double bestScore = -Double.MAX_VALUE;
		for (VillagerProfile p : list) {
			double v = score.applyAsDouble(p);
			if (v > bestScore) {
				best = p;
				bestScore = v;
			}
		}
		return best;
	}

	public static String dateOf(CalendarInstant i) {
		return date(i);
	}

	public static String date(CalendarInstant i) {
		return i.toDate(VillagersConfig.get().startingYear).format();
	}

	private static CalendarInstant parse(String date, CalendarInstant now) {
		try {
			return CalendarInstant.of(CalendarDate.parse(date), VillagersConfig.get().startingYear, now.seasonLength());
		} catch (RuntimeException e) {
			return now;
		}
	}

	/** True if {@code a} is strictly after {@code now}. */
	private static boolean after(CalendarInstant a, CalendarInstant now) {
		return a.asSeasons() > now.asSeasons() + 1e-9;
	}

	private static double daysSince(String date, CalendarInstant now) {
		return (now.asSeasons() - parse(date, now).asSeasons()) * now.seasonLength();
	}
}
