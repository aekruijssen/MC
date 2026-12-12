package akru.villagers.villager;

import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.social.MemoryType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * What a villager says aloud, from who they are and what's on their mind: their needs and mood,
 * what's happened to them lately, the people in their life, their village's leader, laws and
 * quarrels, its guilds and factions, its customs and sayings, and the other villages they've heard
 * of or been to. Pure: the caller describes the villager as a {@link Scene}.
 *
 * <p>Each thing worth saying is a {@link Line} with a weight for how much it's on their mind; one is
 * picked at random by weight, so a hungry villager mostly talks about food but not only. A line
 * about a person, a leader, a law or a village carries the speaker's {@link Line#stance()}, so a
 * listener can agree or disagree ({@link #reply}).
 */
public final class Chatter {
	public enum Topic { GREETING, NEED, MOOD, MEMORY, PERSON, LEADER, POLICY, ISSUE, GROUP, VILLAGE, SAYING, WEATHER, FESTIVAL, WORK, NEWS }

	/**
	 * @param subject what it's about, so a reply can match it ("leader", a village's name, a law, a person's name)
	 * @param stance  -1 against .. 1 for
	 */
	public record Line(Topic topic, String text, double weight, @Nullable String subject, float stance) {
		public static Line of(Topic t, String text, double weight) {
			return new Line(t, text, weight, null, 0);
		}
	}

	/** Something that happened to them lately. */
	public record Recent(MemoryType type, String who, int daysAgo) {
	}

	/** Someone in their life. */
	public record Person(String name, float affinity, String tie, boolean nearby) {
	}

	/**
	 * Another village as they know it.
	 *
	 * @param visited     they've been there themselves
	 * @param newsDays    days since they first heard of it
	 * @param side        which way it lies ("north", ...)
	 * @param faith       its main faith, if known
	 * @param port        it has a dock that boats sail from
	 * @param leader      its leader's name
	 * @param leaderTitle its leader's title
	 * @param hungry      its stores are low
	 * @param unhappy     its people are unhappy
	 * @param oneFamily   one family holds most of its offices and businesses
	 * @param clash       a value its ways go against, as the speaker sees it, or null
	 * @param bigger      it's bigger than home
	 * @param relation    how home stands with it ("At war", "Tense", ...), or null for peace
	 */
	public record Place(String name, boolean visited, int newsDays, String side, @Nullable String faith, boolean port, @Nullable String leader,
			@Nullable String leaderTitle, boolean hungry, boolean unhappy, boolean oneFamily, @Nullable String clash, boolean bigger,
			@Nullable String relation) {
	}

	/** A matter the village is divided on, and where they stand: -1 against, 0 undecided, 1 for. */
	public record Matter(String title, int side) {
	}

	/** A guild, faction, order or militia they belong to. */
	public record Group(String name, String kind, @Nullable String purpose, @Nullable String motto, boolean leads) {
	}

	/**
	 * Everything about the villager that they might talk about.
	 *
	 * @param needs        each need 0..100 (low is bad)
	 * @param warmth       0 cold .. 1 warm
	 * @param temper       0 calm .. 1 volatile
	 * @param curiosity    0 traditional .. 1 curious
	 * @param leaderOpinion how they feel about the leader, -100..100; null if they don't know them
	 * @param policies     the village's policies, by name, 0..100
	 * @param homePort     home has a dock
	 * @param homeFaith    their own faith
	 * @param festival     the festival today, if any
	 */
	public record Scene(String name, String village, boolean child, Mood mood, List<String> moodReasons, Map<Need, Float> needs, Set<Trait> traits,
			float warmth, float temper, float curiosity, String profession, List<Recent> recent, List<Person> people, @Nullable String leader,
			String leaderTitle, boolean isLeader, @Nullable Float leaderOpinion, float legitimacy, Map<String, Float> policies, List<Matter> matters,
			List<Group> groups, List<Place> places, boolean homePort, @Nullable String homeFaith, List<String> sayings, @Nullable String greeting,
			String season, boolean raining, @Nullable String festival, List<String> news, List<String> abroad) {
		public Scene(String name, String village, boolean child, Mood mood, List<String> moodReasons, Map<Need, Float> needs, Set<Trait> traits,
				float warmth, float temper, float curiosity, String profession, List<Recent> recent, List<Person> people, @Nullable String leader,
				String leaderTitle, boolean isLeader, @Nullable Float leaderOpinion, float legitimacy, Map<String, Float> policies, List<Matter> matters,
				List<Group> groups, List<Place> places, boolean homePort, @Nullable String homeFaith, List<String> sayings, @Nullable String greeting,
				String season, boolean raining, @Nullable String festival) {
			this(name, village, child, mood, moodReasons, needs, traits, warmth, temper, curiosity, profession, recent, people, leader, leaderTitle,
					isLeader, leaderOpinion, legitimacy, policies, matters, groups, places, homePort, homeFaith, sayings, greeting, season, raining,
					festival, List.of(), List.of());
		}
	}

	private Chatter() {
	}

	/** Everything this villager might say now, weighted by how much it's on their mind. */
	public static List<Line> lines(Scene s, Random r) {
		List<Line> out = new ArrayList<>();
		needs(s, out, r);
		memories(s, out, r);
		people(s, out, r);
		if (!s.child()) {
			leader(s, out, r);
			policies(s, out, r);
			matters(s, out, r);
			groups(s, out, r);
		}
		places(s, out, r);
		customs(s, out, r);
		mood(s, out, r);
		news(s, out, r);
		return out;
	}

	/**
	 * The talk of the village: what's happened lately at home (from its chronicle: births, deaths,
	 * newcomers, who's taken over where) and, for the grown, word from abroad (wars, realms, ruins).
	 */
	static void news(Scene s, List<Line> out, Random r) {
		// (each piece of news is said as a sentence of its own: it may start with someone's name)
		for (String n : s.news()) {
			String what = capital(stripDot(n)) + ".";
			String text = s.child() ? any(r, "Guess what? " + what, "Did you know? " + what)
					: any(r, "Did you hear? " + what, "Have you heard? " + what, what + " What do you make of that?", "The talk of the village: " + what);
			out.add(new Line(Topic.NEWS, text, 0.9, stripDot(n), 0));
		}
		if (s.child()) {
			return;
		}
		for (String n : s.abroad()) {
			String what = capital(stripDot(n)) + ".";
			out.add(new Line(Topic.NEWS, any(r, "Word from abroad. " + what, "A traveller had news. " + what, what + " Strange times."), 0.5, stripDot(n), 0));
		}
	}

	/** One thing to say, chosen by weight; null if they've nothing to say. */
	@Nullable
	public static Line pick(Scene s, Random r) {
		return pick(lines(s, r), r);
	}

	@Nullable
	public static Line pick(List<Line> lines, Random r) {
		double total = 0;
		for (Line l : lines) {
			total += l.weight();
		}
		if (total <= 0) {
			return null;
		}
		double x = r.nextDouble() * total;
		for (Line l : lines) {
			x -= l.weight();
			if (x <= 0) {
				return l;
			}
		}
		return lines.get(lines.size() - 1);
	}

	private static String any(Random r, String... options) {
		return options[r.nextInt(options.length)];
	}

	private static float need(Scene s, Need n) {
		Float f = s.needs().get(n);
		return f == null ? 60 : f;
	}

	static void needs(Scene s, List<Line> out, Random r) {
		float hunger = need(s, Need.HUNGER);
		if (hunger < 35) {
			out.add(Line.of(Topic.NEED, hunger < 15 ? any(r, "I'm so hungry I could eat a boat.", "When did I last eat? I can't remember.",
					"Is there no bread in all " + s.village() + "?") : any(r, "My stomach's growling.", "I could do with a bite to eat.",
					"Something smells good. Or I'm just hungry."), (40 - hunger) / 4));
		}
		float rest = need(s, Need.REST);
		if (rest < 30) {
			out.add(Line.of(Topic.NEED, any(r, "*yawns* I need my bed.", "I can barely keep my eyes open.", "I was up half the night."), (35 - rest) / 5));
		}
		float warmth = need(s, Need.WARMTH);
		if (warmth < 35) {
			out.add(Line.of(Topic.NEED, any(r, "Brr. I can't get warm.", "My roof lets the wind in.", "I need a better roof over my head."),
					(40 - warmth) / 5));
		}
		float safety = need(s, Need.SECURITY);
		if (safety < 35) {
			out.add(Line.of(Topic.NEED, s.traits().contains(Trait.BRAVE) ? any(r, "Let them come. I'm not afraid.", "Someone has to keep watch.")
					: any(r, "I don't feel safe here any more.", "Did you hear that? Something's out there.", "Lock your door tonight."),
					(40 - safety) / 4));
		}
		float belonging = need(s, Need.BELONGING);
		if (belonging < 30) {
			out.add(Line.of(Topic.NEED, any(r, "I've no one to talk to.", "Everyone's too busy for me.", "I miss having friends about."),
					(35 - belonging) / 6));
		}
		float respect = need(s, Need.RESPECT);
		if (respect < 25 && !s.child()) {
			out.add(Line.of(Topic.NEED, any(r, "No one listens to me.", "I work as hard as anyone, and for what?"), (30 - respect) / 6));
		}
		float fulfil = need(s, Need.FULFILMENT);
		if (fulfil < 25 && !s.child()) {
			out.add(Line.of(Topic.NEED, any(r, "I want to make something of my life.", "Is this all there is? Day after day the same?"),
					(30 - fulfil) / 6));
		}
		float comfort = need(s, Need.COMFORT);
		if (comfort < 30) {
			out.add(Line.of(Topic.NEED, any(r, "The same food every day. I'd give anything for something different.",
					"My bed's like sleeping on stones."), (35 - comfort) / 6));
		}
	}

	static void memories(Scene s, List<Line> out, Random r) {
		for (Recent m : s.recent()) {
			double fresh = Math.max(0.2, 1 - m.daysAgo() / 10.0);
			String who = m.who() == null || m.who().isBlank() ? "them" : m.who();
			String text = switch (m.type()) {
				case RELATIVE_DIED -> any(r, "I miss " + who + ".", "It's not the same without " + who + ".", "*sighs* " + who + " would have liked today.");
				case FRIEND_DIED -> any(r, "I keep thinking of " + who + ".", "Poor " + who + ". Gone too soon.");
				case ATTACKED -> any(r, "I still hear the raiders at night.", "My hands won't stop shaking since the attack.",
						"After what happened, I keep looking over my shoulder.");
				case BORN_CHILD -> any(r, "My little " + who + " is growing so fast!", "Have you seen my " + who + "? The sweetest baby in " + s.village() + ".");
				case FOUND_PARTNER -> any(r, who + " and I are together now!", "I've never been happier. " + who + " is wonderful.");
				case PROMOTED -> any(r, "I've been moving up in my work, you know.", "They say I'm one of the best at my trade now.");
				case NEW_FRIEND -> any(r, "I've been getting on well with " + who + ".", who + " is good company.");
				case QUARREL -> any(r, "I had words with " + who + ". I'm still cross.", who + " can be so stubborn!");
				case GIFT_RECEIVED -> any(r, who + " gave me a gift! Wasn't that kind?", "Look what " + who + " gave me.");
				case HELPED_BY -> any(r, who + " helped me out. I owe them.", "Good sort, " + who + ".");
				case WRONGED_BY -> any(r, "I'll never forgive " + who + ".", "Don't trust " + who + ". I learned that the hard way.");
				case JUSTICE_DONE -> any(r, "Justice was done. Good.", "At least the law did right by me.");
				case CELEBRATED -> any(r, "What a feast that was!", "My feet still ache from all the dancing.");
				case ARRIVED -> any(r, "I'm still finding my way round " + s.village() + ".", "It's a fresh start, coming here.");
				case SAW_FRIEND_LEAVE -> any(r, who + " has gone. It's quiet without them.", "I hope " + who + " is happy wherever they went.");
				case CURED -> any(r, "I thought I was done for, before the cure.", "Every day's a gift after what happened to me.");
				case GOAL_ACHIEVED -> any(r, "I did it, I finally did it!", "All that work, and it paid off.");
				case ZOMBIFIED -> "Grrr... no, sorry. I'm still not myself.";
				case RECONCILED -> any(r, who + " and I made up. I'm glad.", "Life's too short for grudges. " + who + " and I are fine now.");
				case TRADED_WITH -> null;
			};
			if (text != null) {
				double strength = Math.abs(m.type().defaultWeight()) * 4;
				out.add(new Line(Topic.MEMORY, text, strength * fresh, who, Math.signum(m.type().defaultWeight())));
			}
		}
	}

	static void people(Scene s, List<Line> out, Random r) {
		for (Person p : s.people()) {
			if (p.nearby()) {
				continue; // greeted in person, not talked about
			}
			if (p.affinity() >= 60 && p.tie().equals("Partner")) {
				out.add(new Line(Topic.PERSON, any(r, "I can't wait to see " + p.name() + " tonight.", p.name() + " is the best thing that ever happened to me."),
						0.6, p.name(), 1));
			} else if (p.affinity() >= 40) {
				out.add(new Line(Topic.PERSON, any(r, "Have you seen " + p.name() + "? I owe them a drink.", p.name() + " always makes me laugh.",
						"You know " + p.name() + "? Good sort."), 0.4, p.name(), 1));
			} else if (p.affinity() <= -40) {
				out.add(new Line(Topic.PERSON, any(r, "If " + p.name() + " says one more word to me...", "Don't get me started on " + p.name() + ".",
						p.name() + " thinks they're better than the rest of us."), s.traits().contains(Trait.GRUDGE_HOLDER) ? 1.0 : 0.5, p.name(), -1));
			}
		}
	}

	static void leader(Scene s, List<Line> out, Random r) {
		if (s.leader() == null || s.leaderOpinion() == null) {
			return;
		}
		if (s.isLeader()) {
			out.add(new Line(Topic.LEADER, any(r, "Leading " + s.village() + " is no easy thing.", "Everyone wants something from their " + s.leaderTitle().toLowerCase() + "."),
					0.4, "leader", 1));
			return;
		}
		float o = s.leaderOpinion();
		String who = s.leaderTitle() + " " + s.leader();
		if (o > 30) {
			out.add(new Line(Topic.LEADER, any(r, who + " is doing right by us.", "Say what you like, " + who + " cares about " + s.village() + "."),
					0.5, "leader", 1));
		} else if (o < -20 || s.legitimacy() < 35) {
			out.add(new Line(Topic.LEADER, any(r, who + " hasn't a clue what we need.", "I didn't choose " + who + ", and it shows.",
					"Someone ought to tell " + who + " a thing or two."), 0.6 + (35 - Math.min(35, s.legitimacy())) / 30, "leader", -1));
		}
	}

	static void policies(Scene s, List<Line> out, Random r) {
		float taxes = s.policies().getOrDefault("Stores levy", 50f);
		float defence = s.policies().getOrDefault("Defence", 50f);
		float festivals = s.policies().getOrDefault("Festival spending", 50f);
		float outsiders = s.policies().getOrDefault("Welcome for outsiders", 50f);
		float trade = s.policies().getOrDefault("Openness to trade", 50f);
		if (taxes > 60 && (s.traits().contains(Trait.GREEDY) || s.traits().contains(Trait.AMBITIOUS))) {
			out.add(new Line(Topic.POLICY, any(r, "The stores levy is bleeding us dry.", "Half of what I make goes to the stores. Half!"), 0.7, "Stores levy", -1));
		} else if (taxes < 30 && s.warmth() > 0.6) {
			out.add(new Line(Topic.POLICY, "If no one pays into the stores, who feeds the old and the sick?", 0.4, "Stores levy", 1));
		}
		if (defence < 35 && (s.traits().contains(Trait.COWARD) || need(s, Need.SECURITY) < 40)) {
			out.add(new Line(Topic.POLICY, any(r, "We need more guards, not fewer.", "What good are full stores if raiders take them?"), 0.7, "Defence", 1));
		}
		if (festivals < 35 && s.traits().contains(Trait.PIOUS)) {
			out.add(new Line(Topic.POLICY, "They've cut the festival purse. The holy days deserve better.", 0.6, "Festival spending", 1));
		}
		if (outsiders > 65 && s.curiosity() < 0.3) {
			out.add(new Line(Topic.POLICY, any(r, "Too many strangers coming through these days.", "Every week another new face. I liked it how it was."),
					0.6, "Welcome for outsiders", -1));
		} else if (outsiders < 35 && (s.curiosity() > 0.7 || s.traits().contains(Trait.WANDERER))) {
			out.add(new Line(Topic.POLICY, "Why do we turn travellers away? We could learn so much from them.", 0.6, "Welcome for outsiders", 1));
		}
		if (trade < 35 && s.traits().contains(Trait.GREEDY)) {
			out.add(new Line(Topic.POLICY, "Shutting out the traders. Madness. There's money to be made!", 0.5, "Openness to trade", 1));
		}
	}

	static void matters(Scene s, List<Line> out, Random r) {
		for (Matter m : s.matters()) {
			if (m.side() > 0) {
				out.add(new Line(Topic.ISSUE, any(r, "About " + lower(m.title()) + ": I'm all for it.", "Mark me down in favour, on " + lower(m.title()) + "."),
						0.5, m.title(), 1));
			} else if (m.side() < 0) {
				out.add(new Line(Topic.ISSUE, any(r, "This business about " + lower(m.title()) + "? Over my dead body.",
						"I'll speak against " + lower(m.title()) + " at the next meeting."), 0.5, m.title(), -1));
			}
		}
	}

	static void groups(Scene s, List<Line> out, Random r) {
		for (Group g : s.groups()) {
			String text = switch (g.kind()) {
				case "Guild" -> g.leads() ? "The " + g.name() + " looks to me to keep standards up." : any(r, "The " + g.name() + " meets after work.",
						"Proud to be one of the " + g.name() + ".");
				case "Faction" -> g.purpose() != null ? "The " + g.name() + " is right: " + lower(stripDot(g.purpose())) + "."
						: "You should hear what the " + g.name() + " has to say.";
				case "Religious order" -> any(r, "I'll be at prayers with the " + g.name() + " tonight.", "Faith keeps us going.");
				case "Militia" -> any(r, "Drill again tomorrow. The captain's a hard one.", "I'd stand on the wall for any of you.");
				case "Kingdom" -> g.leads() ? any(r, "Long may the " + g.name() + " stand!", "Half the valley answers to us now. Who'd have thought it?",
						"The tribute's come in from the other villages of the realm.")
						: s.temper() > 0.4 || s.traits().contains(Trait.SCHEMER) ? any(r, "Why should we send our tribute to " + g.purpose() + "?",
								"The " + g.name() + "... we were free once, you know.")
								: any(r, "We're part of the " + g.name() + " now. " + g.purpose() + " keeps the peace, I'll give it that.",
										"Whatever happens, the " + g.name() + " stands by its own.");
				default -> "The " + g.name() + " could use more members, you know.";
			};
			if (g.motto() != null && !g.motto().isBlank() && text.length() < 40) {
				text += " As we say: \"" + stripDot(g.motto()) + ".\"";
			}
			out.add(new Line(Topic.GROUP, text, 0.4, g.name(), 1));
		}
	}

	static void places(Scene s, List<Line> out, Random r) {
		for (Place p : s.places()) {
			double w = 0.35;
			String text;
			float stance = 0;
			if (p.relation() != null && p.relation().startsWith("ruin:")) {
				String fate = p.relation().substring(5);
				text = any(r, "There are ruins out to the " + p.side() + ". " + p.name() + ", it was. They say " + fate + ".",
						"Don't go poking about in the ruins of " + p.name() + ". Bad luck, that place.",
						"My grandmother said " + p.name() + " was a fine village, before " + fate + ".");
				out.add(new Line(Topic.VILLAGE, text, 0.3, p.name(), 0));
				continue;
			}
			if (p.relation() != null && (p.relation().contains("war") || p.relation().contains("Raiding"))) {
				text = any(r, "If " + p.name() + " comes again, we'll be ready.", p.name() + "... after what they've done, I can't forgive them.");
				w = 1.0;
				stance = -1;
			} else if (p.newsDays() <= 3 && !p.visited()) {
				text = any(r, "Have you heard? There's a village called " + p.name() + ", off to the " + p.side() + ".",
						"A traveller told me of a place called " + p.name() + ", out " + p.side() + ". I wonder what it's like.");
				w = 0.9;
			} else if (p.visited() && p.leader() != null && p.clash() != null) {
				text = "When I was in " + p.name() + ", their " + lower(p.leaderTitle() == null ? "leader" : p.leaderTitle()) + ", " + p.leader() + ", "
						+ any(r, "was a fool: ", "was no better than a tyrant: ") + p.clash() + ".";
				stance = -1;
				w = 0.6;
			} else if (p.visited() && p.hungry()) {
				text = "I was in " + p.name() + ". Their stores were near empty; I don't know how they'll get through the winter.";
				stance = -0.5f;
			} else if (p.visited() && p.oneFamily()) {
				text = "In " + p.name() + ", one family runs everything. I wouldn't want to live like that.";
				stance = -1;
			} else if (p.visited() && p.unhappy()) {
				text = "The folk in " + p.name() + " looked so miserable when I was there.";
				stance = -0.5f;
			} else if (p.port() && !s.homePort()) {
				text = any(r, p.name() + " has a port, with ships from all over. I wish we were as far along as them.",
						"Imagine having a port like " + p.name() + "'s, ships coming and going.");
				stance = 1;
			} else if (p.faith() != null && s.homeFaith() != null && !p.faith().equals(s.homeFaith())) {
				text = (p.visited() ? "In " + p.name() + " they all follow " : "I hear they follow ") + p.faith() + (p.visited() ? "." : " in " + p.name() + ".");
				stance = s.curiosity() > 0.6 ? 0.5f : -0.5f;
			} else if (p.bigger() && s.traits().contains(Trait.AMBITIOUS)) {
				text = "One day " + s.village() + " will be as big as " + p.name() + ". Bigger.";
				stance = 1;
			} else if (p.visited() && s.traits().contains(Trait.WANDERER)) {
				text = "I'd go back to " + p.name() + " tomorrow if I could.";
				stance = 1;
			} else {
				continue;
			}
			if (s.traits().contains(Trait.GOSSIP)) {
				w *= 1.6;
			}
			out.add(new Line(Topic.VILLAGE, text, w, p.name(), stance));
		}
	}

	static void customs(Scene s, List<Line> out, Random r) {
		if (!s.sayings().isEmpty()) {
			String saying = s.sayings().get(Math.floorMod((s.name() + s.season()).hashCode(), s.sayings().size()));
			out.add(Line.of(Topic.SAYING, any(r, "As we say in " + s.village() + ": \"" + stripDot(saying) + ".\"", stripDot(saying) + ", as my mother used to say."),
					0.3));
		}
		if (s.festival() != null) {
			out.add(Line.of(Topic.FESTIVAL, any(r, "Happy " + s.festival() + "!", "It's " + s.festival() + "! Everyone to the square!",
					"I love " + s.festival() + "."), 2.0));
		}
		if (s.raining()) {
			out.add(Line.of(Topic.WEATHER, any(r, "Rain, rain, rain.", "Good for the crops, I suppose.", "I'm soaked through."), 0.4));
		} else if (s.season().equalsIgnoreCase("winter")) {
			out.add(Line.of(Topic.WEATHER, any(r, "Winter's biting hard this year.", "I hope the stores last till spring."), 0.3));
		} else if (s.season().equalsIgnoreCase("summer")) {
			out.add(Line.of(Topic.WEATHER, any(r, "What a fine day.", "Hot enough to bake bread on the stones."), 0.2));
		}
	}

	static void mood(Scene s, List<Line> out, Random r) {
		switch (s.mood()) {
			case MISERABLE, STRESSED -> {
				String why = s.moodReasons().isEmpty() ? null : s.moodReasons().get(0);
				out.add(Line.of(Topic.MOOD, why != null ? any(r, "Everything's going wrong. " + capital(stripDot(why)) + ".", "*sighs* " + capital(stripDot(why)) + ".")
						: any(r, "Leave me be.", "What a rotten day."), 1.2));
			}
			case HAPPY, INSPIRED -> out.add(Line.of(Topic.MOOD, any(r, "What a day!", "*hums a tune*", "Life's good in " + s.village() + "."), 0.4));
			default -> {
			}
		}
		if (s.child()) {
			out.add(Line.of(Topic.MOOD, any(r, "Tag! You're it!", "When I grow up I'm going to be a " + (s.profession().isBlank() ? "hero" : s.profession()) + "!",
					"Catch me if you can!"), 0.6));
		}
	}

	/** What they say on going to do something, or null to go quietly. */
	@Nullable
	public static String onDuty(Duties.Duty to, Scene s, @Nullable String wares, long timeOfDay, Random r) {
		return switch (to) {
			case SCHOOL -> s.child() ? any(r, "Off to lessons!", "I hope we do sums today.", "*drags feet* School again...") : "Time to teach.";
			case KEEP -> any(r, "Time to open up.", "Back to work.", "Work won't do itself.");
			case OFFICE -> any(r, "Duty calls at the hall.", "Another day of petitions.");
			case WATCH -> any(r, "On watch. Keep your eyes open.", "My turn on the watch.");
			case MARKET -> wares == null ? "Off to market." : any(r, "Fresh " + wares + "! Off to market.", "Let's see what my " + wares + " fetch at market today.");
			case BUILD -> any(r, "Back to the road.", "Grab a shovel, there's road to lay.");
			case TAVERN -> need(s, Need.BELONGING) < 40 ? any(r, "I need some company.", "Maybe someone at the tavern will talk to me.")
					: any(r, "I could do with a drink.", "A break, finally.", "Who's buying the first round?");
			case FESTIVAL -> s.festival() == null ? "To the square!" : any(r, "To the square for " + s.festival() + "!", "Happy " + s.festival() + "!",
					"Come on, it's " + s.festival() + "!");
			case DELIVER -> any(r, "Another load for the stores.", "That's today's lot. Off to the storehouse.");
			case WATER -> any(r, "Off to the well.", "Water first, then breakfast.");
			case FARM -> any(r, "Out to the fields.", "The animals won't feed themselves.", "Back to the farm.");
			case WORK -> any(r, "To work, then.", "Plenty to do today.", "Back at it.", "No rest for the busy.");
			case TEACH -> any(r, "The young ones could stand to hear how it was done in my day.", "Let's see what the children make of an old one's tales.");
			case APPRENTICE -> any(r, "I'm learning the trade!", "Today I'll get it right.", "Do I have to sweep again?");
			case PLAY -> any(r, "Last one to the square's a rotten egg!", "Let's play!", "Tag! You're it!");
			case REST -> any(r, "My old bones want some sun.", "I'll just sit a while.", "Time to watch the world go by.");
			case NONE -> {
				long t = Math.floorMod(timeOfDay, 24000L);
				yield t >= 12000 ? any(r, "Time for bed.", "*yawns* Bed for me.", "Good night, all.") : null;
			}
		};
	}

	/**
	 * How a listener answers a line: agreeing if they feel the same way, arguing if not (sharply if
	 * they're quick-tempered), or just making the right noise.
	 *
	 * @param listenerStance how the listener feels about the line's subject, -1..1; 0 if they've no view
	 */
	public static Reply reply(Line said, Scene listener, float listenerStance, Random r) {
		if (said.subject() == null || said.stance() == 0 || listenerStance == 0) {
			return new Reply(switch (said.topic()) {
				case NEED -> any(r, "You and me both.", "Here, come and sit down.", "Hang in there.");
				case MEMORY -> said.stance() < 0 ? any(r, "I'm so sorry.", "That's hard. I'm here if you need me.") : any(r, "That's wonderful!", "Good for you!");
				case SAYING -> any(r, "Wise words.", "So they say.");
				case FESTIVAL -> any(r, "And to you!", "I'll see you there!");
				case WEATHER -> any(r, "Isn't it just.", "Mm.");
				case NEWS -> any(r, "I heard the same!", "No! Really?", "Well, I never.", "Times are changing.", "So I'm told.", "Let's hope it's for the best.");
				default -> any(r, "Hm.", "Is that so?", "Mm-hm.", "You don't say.");
			}, 0);
		}
		boolean agree = Math.signum(said.stance()) == Math.signum(listenerStance);
		if (agree) {
			return new Reply(any(r, "Aye, I've said the same.", "You're right about that.", "My thoughts exactly.", "Couldn't agree more."), 1);
		}
		if (listener.temper() > 0.7) {
			return new Reply(any(r, "Rubbish! You've got it all wrong.", "How can you say that?!", "Don't be a fool."), -2);
		}
		return new Reply(any(r, "I'm not so sure about that.", "I see it differently.", "Hm. We'll have to disagree."), -1);
	}

	/**
	 * A reply and how it went: 1 they agreed, 0 small talk, -1 they disagreed, -2 it turned into a
	 * row.
	 */
	public record Reply(String text, int how) {
	}

	/**
	 * A culture's greeting as said and done: the words, if any are quoted, and the gesture otherwise
	 * ({@code Two claps and "May your herds grow."} gives "*two claps* May your herds grow.").
	 */
	public static String greeting(@Nullable String greeting, String village) {
		if (greeting == null || greeting.isBlank()) {
			return "Welcome to " + village + ".";
		}
		int q = greeting.indexOf('"');
		String gesture = (q >= 0 ? greeting.substring(0, q) : greeting).trim();
		gesture = gesture.replaceAll("[:,.]?\\s*(and|with)?\\s*$", "").trim();
		String words = null;
		if (q >= 0) {
			int end = greeting.indexOf('"', q + 1);
			words = greeting.substring(q + 1, end > q ? end : greeting.length()).trim();
		}
		StringBuilder b = new StringBuilder();
		if (!gesture.isEmpty()) {
			b.append('*').append(lower(gesture)).append("* ");
		}
		b.append(words != null ? words : "Welcome to " + village + ".");
		return b.toString().trim();
	}

	static String lower(String s) {
		return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
	}

	static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	static String stripDot(String s) {
		String t = s.trim();
		while (t.endsWith(".") || t.endsWith("!")) {
			t = t.substring(0, t.length() - 1);
		}
		return t;
	}
}
