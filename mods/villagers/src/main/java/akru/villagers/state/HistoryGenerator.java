package akru.villagers.state;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.personality.TraitGenerator;
import akru.villagers.villager.skills.JobRank;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.skills.Specialisations;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.SocialLogic;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.SocietyTemplate;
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
 * Invents a believable past for villages as they are now: the living villagers become the latest
 * generation of family trees that go back to the village's founding, with ancestors who lived and
 * died, siblings who moved away, partnerships, careers and raids; then {@link SocietyGenerator} gives the
 * village the customs, faith, leaders, guilds, places, holidays and politics that grew up around them.
 *
 * <p>Works backwards from the living so everything stays consistent with the world: every parent was
 * a Young adult or Adult when their child was born, nobody outlives the 7-year lifespan, and the
 * dead were never in two places at once. Pure logic: no Minecraft world needed.
 */
public final class HistoryGenerator {
	/** Parents are Young adults or Adults when a child is born: 8..24 seasons old. */
	static final double PARENT_MIN = LifeStage.YOUNG_ADULT.startSeasons();
	static final double PARENT_MAX = LifeStage.ELDER.startSeasons();
	static final double LIFESPAN = LifeStage.LIFESPAN_SEASONS;
	/** Most generated people per village (keeps big villages and long histories bounded). */
	public static final int MAX_PEOPLE_PER_VILLAGE = 400;

	private HistoryGenerator() {
	}

	/** A villager alive in the world now. */
	public record Living(String profileId, CalendarInstant birth, String given, String family, String profession) {
	}

	/** A village to give a past to. */
	public record VillageInput(int id, String name, List<String> givenNames, List<String> familyNames,
			Map<Trait, Double> traitBias, List<Living> living, SocietyTemplate society) {
		public VillageInput(int id, String name, List<String> givenNames, List<String> familyNames, Map<Trait, Double> traitBias, List<Living> living) {
			this(id, name, givenNames, familyNames, traitBias, living, SocietyTemplate.DEFAULT);
		}
	}

	public record Options(CalendarInstant today, double years, int startingYear, List<String> professions,
			Map<String, Skill> professionSkills, Map<String, List<Specialisations.Option>> specialisations, long seed) {
	}

	// ------------------------------------------------------------------ the people being made

	static final class Node {
		final String key;
		@Nullable String profileId;
		final boolean living;
		double birth;
		double end = Double.NaN; // death or leaving, NaN = alive now
		String status = "alive";
		String deathCause;
		String given;
		String family;
		String profession;
		Node p1;
		Node p2;
		Node partner;
		double partnered = Double.NaN;
		final List<Node> children = new ArrayList<>();
		Personality personality;
		Set<Trait> traits;
		float skill;
		String specialisation;
		double journeymanAt = Double.NaN;
		double masterAt = Double.NaN;
		final List<Scenario.MemoryEntry> memories = new ArrayList<>();
		final List<Scenario.Relation> relations = new ArrayList<>();
		final List<Scenario.FactEntry> knowledge = new ArrayList<>();
		final List<String[]> history = new ArrayList<>(); // {seasons as string, text}

		Node(String key, boolean living) {
			this.key = key;
			this.living = living;
		}

		boolean aliveAt(double t) {
			return birth <= t && (Double.isNaN(end) || t < end);
		}

		double lastChildBirth() {
			return children.stream().mapToDouble(c -> c.birth).max().orElse(birth + PARENT_MIN);
		}

		String name() {
			return given + " " + family;
		}
	}

	// ------------------------------------------------------------------ generation

	public static Scenario generate(List<VillageInput> villages, Options o) {
		Scenario s = new Scenario();
		s.name = "generated";
		s.description = "A " + (int) Math.round(o.years()) + "-year history generated for " + villages.size() + " village(s).";
		s.date = format(o.today().asSeasons(), o);
		for (VillageInput v : villages) {
			s.villages.add(village(v, o, new Random(o.seed() * 31 + v.id())));
		}
		return s;
	}

	static Scenario.ScenarioVillage village(VillageInput v, Options o, Random random) {
		double now = o.today().asSeasons();
		double founded = now - Math.max(1.0, o.years()) * 4.0;
		List<Node> people = new ArrayList<>();
		int[] counter = {0};

		List<Node> living = new ArrayList<>();
		for (Living l : v.living()) {
			Node n = new Node("v" + v.id() + "-" + (counter[0]++), true);
			n.profileId = l.profileId();
			n.birth = l.birth().asSeasons();
			n.given = l.given();
			n.family = l.family();
			n.profession = l.profession();
			living.add(n);
			people.add(n);
		}
		living.sort(Comparator.comparingDouble(n -> n.birth));

		// raids: moments when monsters killed people
		List<Double> raids = new ArrayList<>();
		int raidCount = (int) Math.round(o.years() / 12.0 + random.nextDouble());
		for (int i = 0; i < raidCount; i++) {
			raids.add(founded + random.nextDouble() * (now - founded - 0.5));
		}

		// ancestry: oldest first, so a couple's own parents exist before anyone checks for kinship
		for (Node n : living) {
			giveParents(n, people, living, founded, v, random, counter, o);
		}
		// brothers and sisters who didn't stay
		addSiblings(people, founded, now, v, random, counter);
		// partners among the living who have no children (yet)
		pairLiving(living, random);
		// fates of everyone who isn't alive in the world today
		decideFates(people, now, raids, random);

		people.sort(Comparator.comparingDouble(n -> n.birth));
		for (Node n : people) {
			character(n, v, o, random, now);
		}
		for (Node n : living) {
			livingDetails(n, living, people, v, o, random, now, founded, raids);
		}
		for (Node n : people) {
			lifeHistory(n, v, o, now);
		}
		return toScenario(v, people, founded, now, raids, o, random);
	}

	/** Find or invent this person's parents (unless they were born before the village was founded). */
	private static void giveParents(Node n, List<Node> people, List<Node> living, double founded, VillageInput v, Random random,
			int[] counter, Options o) {
		if (n.p1 != null || n.birth < founded || people.size() >= MAX_PEOPLE_PER_VILLAGE) {
			return;
		}
		// 1. an existing couple who could have had this child (siblings!)
		List<Node[]> couples = new ArrayList<>();
		Set<Node> seen = new HashSet<>();
		for (Node a : people) {
			if (a.partner != null && seen.add(a) && seen.add(a.partner) && canParent(a, a.partner, n) && !wouldBeKin(a, a.partner, n.partner)) {
				couples.add(new Node[]{a, a.partner});
			}
		}
		double olderHistory = Math.max(0, Math.min(1, (o.today().asSeasons() - n.birth) / Math.max(1, o.years() * 4)));
		if (!couples.isEmpty() && random.nextDouble() < 0.45 + 0.4 * olderHistory) {
			Node[] c = couples.get(random.nextInt(couples.size()));
			setParents(n, c[0], c[1]);
			return;
		}
		// 2. two living villagers who could be the parents (they become partners)
		if (n.living && random.nextDouble() < 0.6) {
			List<Node> candidates = living.stream().filter(x -> x != n && x.partner == null && ageFits(x, n.birth)).toList();
			for (int tries = 0; tries < 6 && candidates.size() >= 2; tries++) {
				Node a = candidates.get(random.nextInt(candidates.size()));
				Node b = candidates.get(random.nextInt(candidates.size()));
				if (a != b && !related(a, b)) {
					partner(a, b, Math.min(n.birth - 0.5, Math.max(a.birth, b.birth) + PARENT_MIN));
					setParents(n, a, b);
					return;
				}
			}
		}
		// 3. new parents who are no longer here
		Node a = new Node("v" + v.id() + "-" + (counter[0]++), false);
		Node b = new Node("v" + v.id() + "-" + (counter[0]++), false);
		a.birth = n.birth - (PARENT_MIN + 1 + random.nextDouble() * (PARENT_MAX - PARENT_MIN - 4));
		b.birth = clamp(a.birth + (random.nextDouble() * 6 - 3), n.birth - PARENT_MAX + 0.5, n.birth - PARENT_MIN - 0.5);
		a.family = n.family;
		a.given = pick(v.givenNames(), random, "Ada");
		b.family = pick(v.familyNames(), random, "Smith");
		b.given = pick(v.givenNames(), random, "Bram");
		partner(a, b, Math.max(a.birth, b.birth) + PARENT_MIN + random.nextDouble() * Math.max(0, n.birth - Math.max(a.birth, b.birth) - PARENT_MIN));
		people.add(a);
		people.add(b);
		setParents(n, a, b);
		giveParents(a, people, living, founded, v, random, counter, o);
		giveParents(b, people, living, founded, v, random, counter, o);
		familyNameDown(a); // a may have joined an older family above
	}

	/** Children carry their first parent's family name, all the way down. */
	private static void familyNameDown(Node n) {
		for (Node c : n.children) {
			if (c.p1 == n && !n.family.equals(c.family)) {
				c.family = n.family;
				familyNameDown(c);
			}
		}
	}

	/**
	 * Whether making {@code a} and {@code b} the parents of someone would make that person close kin
	 * (sibling or first cousin) of their own partner.
	 */
	private static boolean wouldBeKin(Node a, Node b, @Nullable Node partner) {
		if (partner == null) {
			return false;
		}
		Set<Node> partnerSide = ancestors(partner, 2);
		partnerSide.add(partner);
		Set<Node> childSide = ancestors(a, 1);
		childSide.addAll(ancestors(b, 1));
		childSide.add(a);
		childSide.add(b);
		for (Node x : childSide) {
			if (partnerSide.contains(x)) {
				return true;
			}
		}
		return false;
	}

	private static boolean ageFits(Node parent, double childBirth) {
		double age = childBirth - parent.birth;
		return age >= PARENT_MIN && age < PARENT_MAX && (Double.isNaN(parent.end) || parent.end > childBirth);
	}

	private static boolean canParent(Node a, Node b, Node child) {
		if (!ageFits(a, child.birth) || !ageFits(b, child.birth) || a.children.size() >= 6) {
			return false;
		}
		if (!Double.isNaN(a.partnered) && a.partnered > child.birth) {
			return false;
		}
		for (Node c : a.children) {
			if (Math.abs(c.birth - child.birth) < 1.0) {
				return false;
			}
		}
		return true;
	}

	private static void setParents(Node child, Node a, Node b) {
		child.p1 = a;
		child.p2 = b;
		a.children.add(child);
		b.children.add(child);
		child.family = a.family; // family names carry across generations
	}

	private static void partner(Node a, Node b, double when) {
		a.partner = b;
		b.partner = a;
		a.partnered = when;
		b.partnered = when;
	}

	/** Siblings, parents or first cousins: not partners. */
	static boolean related(Node a, Node b) {
		Set<Node> ga = ancestors(a, 2);
		Set<Node> gb = ancestors(b, 2);
		ga.add(a);
		gb.add(b);
		for (Node x : ga) {
			if (gb.contains(x)) {
				return true;
			}
		}
		return false;
	}

	private static Set<Node> ancestors(Node n, int depth) {
		Set<Node> out = new HashSet<>();
		if (depth == 0 || n == null) {
			return out;
		}
		for (Node p : new Node[]{n.p1, n.p2}) {
			if (p != null) {
				out.add(p);
				out.addAll(ancestors(p, depth - 1));
			}
		}
		return out;
	}

	/** Couples had more children than the ones who are still around. */
	private static void addSiblings(List<Node> people, double founded, double now, VillageInput v, Random random, int[] counter) {
		Set<Node> done = new HashSet<>();
		for (Node a : new ArrayList<>(people)) {
			Node b = a.partner;
			if (b == null || done.contains(a) || a.children.isEmpty()) {
				continue;
			}
			done.add(a);
			done.add(b);
			double from = Math.max(Math.max(a.birth, b.birth) + PARENT_MIN, a.partnered);
			double to = Math.min(Math.min(a.birth, b.birth) + PARENT_MAX, now - 0.25);
			int extra = random.nextInt(3);
			for (int i = 0; i < extra && people.size() < MAX_PEOPLE_PER_VILLAGE && to > from; i++) {
				double birth = from + random.nextDouble() * (to - from);
				boolean clash = false;
				for (Node c : a.children) {
					clash |= Math.abs(c.birth - birth) < 1.0;
				}
				if (clash) {
					continue;
				}
				Node c = new Node("v" + v.id() + "-" + (counter[0]++), false);
				c.birth = birth;
				c.given = pick(v.givenNames(), random, "Ada");
				c.family = a.family;
				setParents(c, a, b);
				people.add(c);
			}
		}
	}

	private static void pairLiving(List<Node> living, Random random) {
		List<Node> single = new ArrayList<>(living.stream().filter(n -> n.partner == null).toList());
		for (Node a : single) {
			if (a.partner != null || random.nextDouble() > 0.35) {
				continue;
			}
			for (Node b : single) {
				double now = Math.max(a.birth, b.birth);
				if (b != a && b.partner == null && !related(a, b) && Math.abs(a.birth - b.birth) < 8) {
					partner(a, b, now + PARENT_MIN + random.nextDouble() * 2);
					break;
				}
			}
		}
	}

	private static final String[] EARLY_DEATHS = {
			"was taken by a fever", "died in a fall", "was lost in a winter storm", "drowned crossing the river",
			"died of a wasting sickness", "never woke from a long illness"};

	/** Everyone who isn't alive in the world today died or moved away at some point. */
	private static void decideFates(List<Node> people, double now, List<Double> raids, Random random) {
		for (Node n : people) {
			if (n.living) {
				continue;
			}
			double earliest = Math.max(n.birth + 0.1, n.children.isEmpty() ? n.birth + 0.1 : n.lastChildBirth() + 0.25);
			if (n.partner != null && !Double.isNaN(n.partnered)) {
				earliest = Math.max(earliest, n.partnered + 0.1);
			}
			double natural = n.birth + LIFESPAN;
			boolean wouldBeAliveNow = natural > now;
			earliest = Math.min(earliest, now - 0.01); // a child born days ago: the parent died since
			double latest = Math.max(earliest, Math.min(natural, now - 0.01));
			boolean moves = n.children.isEmpty() && n.birth + LifeStage.TEENAGER.startSeasons() < now && random.nextDouble() < (wouldBeAliveNow ? 0.5 : 0.25);
			if (moves) {
				n.status = "moved_away";
				n.end = clamp(n.birth + LifeStage.TEENAGER.startSeasons() + random.nextDouble() * 10, earliest, latest);
				n.deathCause = n.given + " left to seek a life in distant lands";
				continue;
			}
			n.status = "dead";
			if (!wouldBeAliveNow && random.nextDouble() < 0.75) {
				n.end = natural - 0.01;
				n.deathCause = n.name() + " passed away peacefully of old age";
				continue;
			}
			// an early death: a raid if one happened at the right time, otherwise illness or accident
			for (double raid : raids) {
				if (raid >= earliest && raid <= latest && random.nextDouble() < 0.5) {
					n.end = raid;
					n.deathCause = n.name() + " was killed by zombies in a raid";
					break;
				}
			}
			if (Double.isNaN(n.end)) {
				n.end = earliest + random.nextDouble() * (latest - earliest);
				n.deathCause = n.name() + " " + EARLY_DEATHS[random.nextInt(EARLY_DEATHS.length)];
			}
		}
	}

	/** Personality, traits, profession, skill and specialisation, inherited down the family. */
	private static void character(Node n, VillageInput v, Options o, Random random, double now) {
		Node a = n.p1;
		Node b = n.p2;
		n.personality = a != null && a.personality != null
				? Personality.inherit(a.personality, b != null ? b.personality : null, random)
				: Personality.random(random);
		List<Set<Trait>> parentTraits = new ArrayList<>();
		if (a != null && a.traits != null) {
			parentTraits.add(a.traits);
		}
		if (b != null && b.traits != null) {
			parentTraits.add(b.traits);
		}
		n.traits = TraitGenerator.generate(random, n.personality, v.traitBias(), parentTraits);
		if (n.profession == null || n.profession.isBlank()) {
			if (a != null && a.profession != null && random.nextDouble() < 0.4) {
				n.profession = a.profession; // the family trade
			} else if (!o.professions().isEmpty() && random.nextDouble() < 0.9) {
				n.profession = o.professions().get(random.nextInt(o.professions().size()));
			} else {
				n.profession = "minecraft:none";
			}
		}
		Skill primary = o.professionSkills().get(n.profession);
		double until = Double.isNaN(n.end) ? now : n.end;
		double startedWork = n.birth + LifeStage.TEENAGER.startSeasons() + 2; // halfway through the Teenager stage
		double retired = n.birth + LifeStage.ELDER.startSeasons() + 2;
		double worked = Math.max(0, Math.min(until, retired) - startedWork);
		if (primary == null || worked <= 0 || "moved_away".equals(n.status) && until - startedWork < 0) {
			return;
		}
		float pace = 10f / (1f + 0.3f * n.personality.get(Axis.DILIGENCE) + (n.traits.contains(Trait.AMBITIOUS) ? 0.15f : 0f));
		n.skill = (float) Math.min(100, 85 * (1 - Math.exp(-worked / pace)) + random.nextGaussian() * 3);
		n.skill = Math.max(1f, n.skill);
		if (n.skill >= JobRank.JOURNEYMAN.threshold()) {
			n.journeymanAt = startedWork - pace * Math.log(1 - JobRank.JOURNEYMAN.threshold() / 85.0);
			List<Specialisations.Option> options = o.specialisations().getOrDefault(n.profession, List.of());
			n.specialisation = Specialisations.choose(options, n.traits, random);
		}
		if (n.skill >= JobRank.MASTER.threshold()) {
			n.masterAt = startedWork - pace * Math.log(1 - JobRank.MASTER.threshold() / 85.0);
		}
	}

	/** Friendships, rivalries, memories and knowledge for the people alive now. */
	private static void livingDetails(Node n, List<Node> living, List<Node> people, VillageInput v, Options o, Random random,
			double now, double founded, List<Double> raids) {
		// family
		for (Node rel : family(n)) {
			Scenario.Relation r = new Scenario.Relation();
			r.to = rel.key;
			r.name = rel.name();
			r.affinity = (float) clamp(55 + random.nextGaussian() * 15 + 30 * SocialLogic.compatibility(n.personality, n.traits, rel.personality, rel.traits), -20, 100);
			r.trust = (float) clamp(r.affinity * 0.8 + 20, 0, 100);
			r.familiarity = 100;
			n.relations.add(r);
		}
		// neighbours: the longer they've lived side by side, the better they know each other
		List<Scenario.Relation> neighbours = new ArrayList<>();
		for (Node other : living) {
			if (other == n || family(n).contains(other)) {
				continue;
			}
			double together = now - Math.max(n.birth, other.birth);
			float compat = SocialLogic.compatibility(n.personality, n.traits, other.personality, other.traits);
			Scenario.Relation r = new Scenario.Relation();
			r.to = other.key;
			r.name = other.name();
			r.familiarity = (float) clamp(together * 6, 0, 100);
			r.affinity = (float) clamp(compat * 70 + random.nextGaussian() * 18, -100, 100);
			r.trust = (float) clamp(30 + r.affinity * 0.6, 0, 100);
			neighbours.add(r);
		}
		neighbours.sort(Comparator.comparingDouble(r -> -Math.abs(r.affinity) - r.familiarity / 4));
		for (int i = 0; i < Math.min(12, neighbours.size()); i++) {
			Scenario.Relation r = neighbours.get(i);
			n.relations.add(r);
			if (r.affinity >= 40) {
				Node other = byKey(living, r.to);
				double when = Math.max(n.birth, other.birth) + LifeStage.CHILD.startSeasons() + random.nextDouble() * 4;
				if (when < now) {
					memory(n, MemoryType.NEW_FRIEND, other, when, "Became friends with " + other.name(), now);
				}
			}
		}
		// life events
		if (n.partner != null && !Double.isNaN(n.partnered) && n.partnered < now) {
			memory(n, MemoryType.FOUND_PARTNER, n.partner, n.partnered, "Became partners with " + n.partner.name(), now);
		}
		for (Node c : n.children) {
			memory(n, MemoryType.BORN_CHILD, c, c.birth, "Welcomed a child: " + c.given, now);
		}
		for (Node rel : family(n)) {
			if (!rel.living && "dead".equals(rel.status) && rel.end > n.birth && rel.end < now) {
				memory(n, MemoryType.RELATIVE_DIED, rel, rel.end, rel.name() + " died", now);
			}
		}
		if (!Double.isNaN(n.journeymanAt) && n.journeymanAt < now) {
			memory(n, MemoryType.PROMOTED, null, n.journeymanAt, "Became a journeyman", now);
		}
		if (!Double.isNaN(n.masterAt) && n.masterAt < now) {
			memory(n, MemoryType.PROMOTED, null, n.masterAt, "Became a master", now);
		}
		// knowledge: home, how the village began, raids remembered, the craft
		fact(n, "PLACE", "place:village:" + v.id(), "Home: " + v.name(), n.birth, o, null);
		Node founder = people.stream().filter(p -> p.birth < founded && p.partner != null).min(Comparator.comparingDouble(p -> p.birth)).orElse(null);
		String founders = founder != null ? founder.name() + " and " + founder.partner.name() : "settlers from distant lands";
		fact(n, "LORE", "lore:founding:" + v.id(), v.name() + " was founded in " + format(founded, o) + " by " + founders, n.birth + 4, o, null);
		for (double raid : raids) {
			if (raid < now) {
				fact(n, "LORE", "lore:raid:" + v.id() + ":" + format(raid, o), "The zombie raid on " + v.name() + " in " + format(raid, o),
						Math.max(raid, n.birth + 4), o, raid > n.birth + 4 ? null : "the elders");
			}
		}
		Skill primary = o.professionSkills().get(n.profession);
		if (primary != null && !Double.isNaN(n.journeymanAt)) {
			fact(n, "TECHNIQUE", "technique:" + primary.id() + ":journeyman", "Journeyman techniques of " + primary.displayName().toLowerCase(), n.journeymanAt, o, null);
		}
		if (primary != null && !Double.isNaN(n.masterAt)) {
			fact(n, "TECHNIQUE", "technique:" + primary.id() + ":master", "Master techniques of " + primary.displayName().toLowerCase(), n.masterAt, o, null);
		}
		for (Node p : people) {
			if (!p.living && "dead".equals(p.status) && now - p.end < 2 && p.end > n.birth) {
				fact(n, "RUMOUR", "death:hist:" + p.key, p.deathCause, p.end, o, null);
			}
		}
	}

	static List<Node> family(Node n) {
		List<Node> out = new ArrayList<>();
		if (n.p1 != null) {
			out.add(n.p1);
		}
		if (n.p2 != null) {
			out.add(n.p2);
		}
		if (n.partner != null) {
			out.add(n.partner);
		}
		out.addAll(n.children);
		if (n.p1 != null) {
			for (Node sib : n.p1.children) {
				if (sib != n && !out.contains(sib)) {
					out.add(sib);
				}
			}
		}
		return out;
	}

	private static void memory(Node n, MemoryType type, @Nullable Node about, double when, String text, double now) {
		Scenario.MemoryEntry m = new Scenario.MemoryEntry();
		m.type = type.name();
		m.about = about != null ? about.key : null;
		m.text = text;
		double age = Math.max(0, now - when);
		float w = (float) (type.defaultWeight() * Math.exp(-age * 0.35));
		if (type.isLifeEvent() && Math.abs(w) < 0.1f) {
			w = Math.signum(type.defaultWeight()) * 0.1f;
		}
		m.weight = w;
		m.date = String.valueOf(when); // seasons for now; formatted as a date on output
		n.memories.add(m);
	}

	private static void fact(Node n, String kind, String key, String text, double when, Options o, @Nullable String heardFrom) {
		for (Scenario.FactEntry f : n.knowledge) {
			if (f.key.equals(key)) {
				return;
			}
		}
		Scenario.FactEntry f = new Scenario.FactEntry();
		f.kind = kind;
		f.key = key;
		f.text = text;
		f.date = format(Math.min(when, o.today().asSeasons()), o);
		f.heardFrom = heardFrom;
		n.knowledge.add(f);
	}

	private static void lifeHistory(Node n, VillageInput v, Options o, double now) {
		String parents = n.p1 != null ? " to " + n.p1.name() + " and " + n.p2.name() : "";
		n.history.add(new String[]{String.valueOf(n.birth), n.p1 != null ? "Born" + parents + " in " + v.name() + "." : "Born in distant lands."});
		if (n.p1 == null && n.birth + PARENT_MIN < now) {
			n.history.add(new String[]{String.valueOf(n.birth + PARENT_MIN), "Settled in " + v.name() + "."});
		}
		if (!Double.isNaN(n.journeymanAt) && n.journeymanAt < now) {
			n.history.add(new String[]{String.valueOf(n.journeymanAt), "Became a journeyman " + pretty(n.profession) + "."});
			if (n.specialisation != null) {
				n.history.add(new String[]{String.valueOf(n.journeymanAt + 0.01), "Specialised as " + n.specialisation.toLowerCase() + "."});
			}
		}
		if (!Double.isNaN(n.masterAt) && n.masterAt < now) {
			n.history.add(new String[]{String.valueOf(n.masterAt), "Became a master " + pretty(n.profession) + "."});
		}
		if (n.partner != null && !Double.isNaN(n.partnered) && n.partnered < now) {
			n.history.add(new String[]{String.valueOf(n.partnered), "Became partners with " + n.partner.name() + "."});
		}
		for (Node c : n.children) {
			n.history.add(new String[]{String.valueOf(c.birth), "A child was born: " + c.given + "."});
		}
		if (!Double.isNaN(n.end)) {
			n.history.add(new String[]{String.valueOf(n.end), n.deathCause + "."});
		}
	}

	// ------------------------------------------------------------------ output

	private static Scenario.ScenarioVillage toScenario(VillageInput v, List<Node> people, double founded, double now,
			List<Double> raids, Options o, Random random) {
		Scenario.ScenarioVillage sv = new Scenario.ScenarioVillage();
		sv.key = "village-" + v.id();
		sv.bindVillage = v.id();
		sv.founded = format(founded, o);

		// chronicle
		List<String[]> events = new ArrayList<>();
		Node founder = people.stream().filter(p -> p.birth < founded && p.partner != null).min(Comparator.comparingDouble(p -> p.birth)).orElse(null);
		events.add(new String[]{String.valueOf(founded), v.name() + " was founded" + (founder != null ? " by " + founder.name() + " and " + founder.partner.name() : "") + "."});
		for (Node n : people) {
			if (n.birth >= founded && n.birth < now) {
				events.add(new String[]{String.valueOf(n.birth), n.name() + " was born" + (n.p1 != null ? " to " + n.p1.name() + " and " + n.p2.name() : "") + "."});
			}
			if (!Double.isNaN(n.end) && n.end >= founded && n.end < now) {
				events.add(new String[]{String.valueOf(n.end), n.deathCause + "."});
			}
			if (n.partner != null && n.key.compareTo(n.partner.key) < 0 && !Double.isNaN(n.partnered) && n.partnered >= founded && n.partnered < now) {
				events.add(new String[]{String.valueOf(n.partnered), n.name() + " and " + n.partner.name() + " became partners."});
			}
		}
		// raids are events of the village's society (which gives them consequences)
		sv.society = new Society();
		for (double raid : raids) {
			if (raid >= now) {
				continue;
			}
			List<Node> killed = people.stream().filter(n -> !Double.isNaN(n.end) && Math.abs(n.end - raid) < 1e-9).toList();
			HistoricalEvent e = new HistoricalEvent(format(raid, o), HistoricalEvent.Kind.RAID, "Zombies raided " + v.name()
					+ (killed.isEmpty() ? "." : "; " + killed.size() + " " + (killed.size() == 1 ? "villager was" : "villagers were") + " killed."));
			e.deaths = killed.size();
			for (Node k : killed) {
				e.people.add(new Ref(k.key, k.name()));
			}
			sv.society.events.add(e);
		}
		int firstYear = (int) Math.floor(founded / 4);
		int lastYear = (int) Math.floor(now / 4);
		events.sort(Comparator.comparingDouble(e -> Double.parseDouble(e[0])));
		for (String[] e : events) {
			double t = Double.parseDouble(e[0]);
			if (t < now) {
				sv.past.add(format(t, o) + "  " + e[1]);
			}
		}

		// population at the start of each year
		for (int y = firstYear; y <= lastYear; y++) {
			double t = y * 4.0;
			long count = people.stream().filter(n -> n.aliveAt(t) && !(n.p1 == null && n.birth + PARENT_MIN > t && n.birth < founded)).count();
			sv.population.put(String.valueOf(y + o.startingYear()), (int) count);
		}

		for (Node n : people) {
			sv.people.add(person(n, o));
		}
		Map<String, String> skills = new LinkedHashMap<>();
		o.professionSkills().forEach((prof, skill) -> skills.put(prof, skill.id()));
		SocietyGenerator.populate(sv, new SocietyGenerator.Input(v.name(), v.society(), founded, now, o.startingYear(),
				o.today().seasonLength(), skills, random.nextLong()));
		return sv;
	}

	private static Scenario.Person person(Node n, Options o) {
		Scenario.Person p = new Scenario.Person();
		p.key = n.key;
		p.profile = n.profileId;
		p.given = n.given;
		p.family = n.family;
		p.status = n.status;
		p.born = format(n.birth, o);
		if (!Double.isNaN(n.end)) {
			p.died = format(n.end, o);
			p.deathCause = n.deathCause;
		}
		p.profession = n.profession;
		p.specialisation = n.specialisation;
		if (n.p1 != null) {
			p.parents = new ArrayList<>(List.of(n.p1.key, n.p2.key));
		}
		p.partner = n.partner != null ? n.partner.key : null;
		p.traits = n.traits.stream().map(Trait::id).toList();
		p.personality = new LinkedHashMap<>();
		for (Axis a : Axis.values()) {
			p.personality.put(a.name().toLowerCase(), Math.round(n.personality.get(a) * 100) / 100f);
		}
		Skill primary = o.professionSkills().get(n.profession);
		if (primary != null && n.skill > 0) {
			p.skills = new LinkedHashMap<>();
			p.skills.put(primary.id(), Math.round(n.skill * 10) / 10f);
		}
		if (n.living) {
			Goals g = Goals.choose(n.traits, n.personality, new Random(n.key.hashCode()));
			p.goals = g.active().stream().map(Enum::name).toList();
			List<String> achieved = new ArrayList<>();
			if (!n.children.isEmpty()) {
				achieved.add(LifeGoal.START_FAMILY.name());
			}
			if (!Double.isNaN(n.masterAt)) {
				achieved.add(LifeGoal.MASTER_CRAFT.name());
			}
			p.goals = p.goals.stream().filter(x -> !achieved.contains(x)).toList();
			p.achievedGoals = achieved;
			p.relationships = n.relations;
			for (Scenario.MemoryEntry m : n.memories) {
				m.date = format(Double.parseDouble(m.date), o);
			}
			p.memories = n.memories;
			p.knowledge = n.knowledge;
		}
		n.history.sort(Comparator.comparingDouble(h -> Double.parseDouble(h[0])));
		for (String[] h : n.history) {
			if (Double.parseDouble(h[0]) <= o.today().asSeasons()) {
				p.past.add(format(Double.parseDouble(h[0]), o) + "  " + h[1]);
			}
		}
		return p;
	}

	// ------------------------------------------------------------------ helpers

	/** A time in seasons as a YearSeasonDay date. */
	public static String format(double seasons, Options o) {
		return instant(seasons, o.today().seasonLength()).toDate(o.startingYear()).format();
	}

	public static CalendarInstant instant(double seasons, int seasonLength) {
		long idx = (long) Math.floor(seasons + 1e-9);
		int day = Math.min(seasonLength, 1 + (int) Math.floor((seasons - idx + 1e-9) * seasonLength));
		return new CalendarInstant(idx, Math.max(1, day), seasonLength);
	}

	private static String pretty(String id) {
		String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		return path.replace('_', ' ');
	}

	private static String pick(List<String> options, Random random, String fallback) {
		return options.isEmpty() ? fallback : options.get(random.nextInt(options.size()));
	}

	private static double clamp(double v, double lo, double hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	@Nullable
	private static Node byKey(List<Node> nodes, String key) {
		for (Node n : nodes) {
			if (n.key.equals(key)) {
				return n;
			}
		}
		return null;
	}
}
