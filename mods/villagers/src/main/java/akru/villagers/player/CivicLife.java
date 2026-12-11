package akru.villagers.player;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.SocietyUpkeep;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.Succession;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.social.Relationship;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The game side of players belonging to villages: becoming a citizen, standing for office, voting,
 * elections that count their votes, and a player leading a village. The rules are in
 * {@link Citizenship}, {@link Ballot} and {@link Office}.
 */
public final class CivicLife {
	/** Standing a citizen needs to stand for office. */
	public static final double TO_STAND = Reputation.Tier.FRIEND.from;
	/** Villagers who stand at an election (the incumbent stands as well). */
	public static final int VILLAGERS_STANDING = 3;

	private CivicLife() {
	}

	public static boolean on() {
		return VillagersConfig.get().citizenship && VillagersConfig.get().reputation;
	}

	/** The village a player belongs to, if any. */
	@Nullable
	public static Village home(WorldData data, UUID player) {
		String id = player.toString();
		for (Village v : data.villages()) {
			if (v.players.citizens.containsKey(id)) {
				return v;
			}
		}
		return null;
	}

	/** Whether the player leads the village. */
	public static boolean leads(Village v, UUID player) {
		return v.society != null && v.society.governance.leader != null && player.equals(Citizenship.player(v.society.governance.leader));
	}

	/** The player is in the village today. */
	public static void present(WorldData data, Village v, PlayerEntity player) {
		if (v.players.of(player.getUuidAsString(), player.getName().getString()).seen(PlayerLife.today(data))) {
			data.markDirty();
		}
	}

	public static Citizenship.Rules rules(Village v) {
		Governance g = v.society == null ? null : v.society.governance;
		return Citizenship.rules(g == null ? GovernmentType.ELDER_COUNCIL : g.type, g == null ? 50f : g.policy(Governance.Policy.OUTSIDERS));
	}

	/** Where the player stands on becoming a citizen of {@code v}. */
	public static Citizenship.Verdict verdict(WorldData data, Village v, UUID player) {
		Village home = home(data, player);
		boolean atWar = false;
		if (home != null && home != v) {
			var r = data.world.relation(home.id, v.id);
			atWar = r != null && r.status == akru.villagers.world.Relation.Status.WAR;
		}
		Standing s = v.players.standing.get(player.toString());
		return Citizenship.apply(rules(v), PlayerLife.score(data, v, player), s == null ? 0 : s.days, home == null || home == v ? null : home.name, atWar,
				home == v);
	}

	// ------------------------------------------------------------------ citizenship

	public static String apply(WorldData data, Village v, PlayerEntity player) {
		if (!on()) {
			return "Citizenship is turned off on this server.";
		}
		Citizenship.Verdict verdict = verdict(data, v, player.getUuid());
		if (!verdict.ok()) {
			return verdict.reason();
		}
		String name = player.getName().getString();
		String date = Views.date(data.calendar.now());
		v.players.citizens.put(player.getUuidAsString(), new VillagePlayers.Citizen(name, date));
		v.addChronicle(date + "  " + name + " became a citizen of " + v.name + ".");
		PlayerLife.deed(data, v, player.getUuid(), name, "Became one of us", 3);
		data.markDirty();
		return verdict.reason() + (v.society != null && v.society.governance.type == GovernmentType.ELECTED_MAYOR
				? " You can vote at our elections" + (PlayerLife.score(data, v, player.getUuid()) >= TO_STAND ? ", and stand in them." : ".")
				: "");
	}

	/** Gives up citizenship (and office, and candidacy). Returns what's said, or null if they weren't a citizen anywhere. */
	@Nullable
	public static String leave(WorldData data, UUID player, String why) {
		Village v = home(data, player);
		if (v == null) {
			return null;
		}
		VillagePlayers.Citizen c = v.players.citizens.remove(player.toString());
		String date = Views.date(data.calendar.now());
		v.addChronicle(date + "  " + c.name + " " + why + ".");
		Ref me = Citizenship.ref(player, c.name);
		if (v.players.ballot != null) {
			v.players.ballot.candidates.removeIf(x -> x.id.equals(me.id));
			v.players.ballot.votes.remove(player.toString());
		}
		if (leads(v, player)) {
			v.society.vacate(me.id, date, why).forEach(l -> v.addChronicle(date + "  " + l));
		}
		data.markDirty();
		return "You're no longer a citizen of " + v.name + ".";
	}

	/** Puts the player forward (or withdraws them) at their village's elections. */
	public static String stand(WorldData data, PlayerEntity player, boolean stand) {
		Village v = home(data, player.getUuid());
		if (v == null) {
			return "You're not a citizen anywhere. Become one first (/villagers citizenship apply in the village).";
		}
		if (v.society == null || v.society.governance.type != GovernmentType.ELECTED_MAYOR) {
			return v.name + " doesn't hold elections.";
		}
		VillagePlayers.Citizen c = v.players.citizens.get(player.getUuidAsString());
		Ref me = Citizenship.ref(player.getUuid(), player.getName().getString());
		if (!stand) {
			c.stands = false;
			if (v.players.ballot != null) {
				v.players.ballot.candidates.removeIf(x -> x.id.equals(me.id));
			}
			data.markDirty();
			return "You won't stand at the next election in " + v.name + ".";
		}
		double score = PlayerLife.score(data, v, player.getUuid());
		if (score < TO_STAND) {
			return "The people of " + v.name + " don't know you well enough to vote for you yet (you need to be a "
					+ Reputation.Tier.FRIEND.displayName().toLowerCase() + " of the village).";
		}
		c.stands = true;
		Ballot b = v.players.ballot;
		if (b != null && !b.stands(me.id)) {
			b.candidates.add(new Ballot.Candidate(me.id, me.name, true, Ballot.playerAppeal(score)));
			v.addChronicle(Views.date(data.calendar.now()) + "  " + me.name + " stood for " + v.society.governance.title() + ".");
		}
		data.markDirty();
		String when = v.society.governance.nextElection;
		return "You'll stand for " + v.society.governance.title() + " of " + v.name + (when != null ? " at the election on " + when : "") + ".";
	}

	/** A citizen's vote at their village's coming election. */
	public static String vote(WorldData data, PlayerEntity player, String candidate) {
		Village v = home(data, player.getUuid());
		if (v == null) {
			return "Only citizens vote. You're not a citizen anywhere.";
		}
		Ballot b = v.players.ballot;
		if (b == null) {
			return v.name + " has no election coming" + (v.society != null && v.society.governance.nextElection != null
					? " yet; the candidates are named " + Ballot.NOTICE_DAYS + " days before " + v.society.governance.nextElection : "") + ".";
		}
		Ballot.Candidate c = b.candidate(candidate);
		if (c == null) {
			return "Nobody called " + candidate + " is standing. The candidates: " + String.join(", ", b.candidates.stream().map(x -> x.name).toList()) + ".";
		}
		b.votes.put(player.getUuidAsString(), c.id);
		data.markDirty();
		return "You voted for " + c.name + " in " + v.name + ". The votes are counted on " + b.date + ".";
	}

	// ------------------------------------------------------------------ elections

	/** Day index of a date such as "3 Sp Y12". */
	static long dayOf(String date, CalendarInstant now) {
		try {
			return VillageLife.dayIndex(CalendarInstant.of(CalendarDate.parse(date), VillagersConfig.get().startingYear, now.seasonLength()));
		} catch (RuntimeException e) {
			return VillageLife.dayIndex(now);
		}
	}

	/** Names the candidates for the coming election. */
	public static Ballot open(WorldData data, Village v, CalendarInstant now, Random random) {
		Society s = v.society;
		Governance g = s.governance;
		Ballot b = new Ballot();
		b.date = g.nextElection != null ? g.nextElection : SocietyLife.dateOf(now);
		b.day = dayOf(b.date, now);
		List<VillagerProfile> adults = SocietyUpkeep.adults(data, v, now);
		Map<VillagerProfile, Double> appeal = new HashMap<>();
		for (VillagerProfile p : adults) {
			appeal.put(p, Succession.respect(SocietyUpkeep.candidate(s, p, now)));
		}
		List<VillagerProfile> standing = new ArrayList<>(adults);
		Map<VillagerProfile, Double> luck = new HashMap<>();
		standing.forEach(p -> luck.put(p, appeal.get(p) + random.nextDouble() * 0.5));
		standing.sort(Comparator.comparingDouble((VillagerProfile p) -> -luck.get(p)));
		VillagerProfile incumbent = SocietyLife.profile(data, g.leader);
		List<VillagerProfile> chosen = new ArrayList<>(standing.subList(0, Math.min(VILLAGERS_STANDING, standing.size())));
		if (incumbent != null && adults.contains(incumbent) && !chosen.contains(incumbent)) {
			chosen.add(incumbent);
		}
		for (VillagerProfile p : chosen) {
			b.candidates.add(new Ballot.Candidate(p.profileId.toString(), p.displayName(), false, appeal.get(p)));
		}
		for (Map.Entry<String, VillagePlayers.Citizen> e : v.players.citizens.entrySet()) {
			UUID id = UUID.fromString(e.getKey());
			double score = PlayerLife.score(data, v, id);
			boolean sitting = leads(v, id);
			if ((e.getValue().stands || sitting) && score >= TO_STAND) {
				Ref r = Citizenship.ref(id, e.getValue().name);
				b.candidates.add(new Ballot.Candidate(r.id, r.name, true, Ballot.playerAppeal(score)));
			}
		}
		v.players.ballot = b;
		if (!b.candidates.isEmpty()) {
			String names = String.join(", ", b.candidates.stream().map(c -> c.name).toList());
			v.addChronicle(SocietyLife.dateOf(now) + "  The candidates for " + g.title() + " at the election on " + b.date + ": " + names + ".");
			v.players.announce = "An election for " + g.title() + " of " + v.name + " on " + b.date + ". Standing: " + names
					+ ". Vote with /villagers vote <name>.";
		}
		data.markDirty();
		return b;
	}

	public record Held(@Nullable Ref winner, @Nullable Ref runnerUp, String margin, int playerVotes) {
	}

	/**
	 * Counts the votes. Used by the village's own election day; opens a ballot on the spot if none
	 * was posted. Clears the ballot.
	 */
	public static Held hold(WorldData data, Village v, List<VillagerProfile> adults, CalendarInstant now, Random random) {
		Society s = v.society;
		Governance g = s.governance;
		Ballot b = v.players.ballot != null ? v.players.ballot : open(data, v, now, random);
		// a citizen who has since fallen out of favour can't win on old standing
		for (Ballot.Candidate c : b.candidates) {
			UUID p = c.player ? Citizenship.player(new Ref(c.id, c.name)) : null;
			if (p != null) {
				c.appeal = Ballot.playerAppeal(PlayerLife.score(data, v, p));
			}
		}
		List<Ballot.Voter> voters = new ArrayList<>();
		for (VillagerProfile p : adults) {
			Map<String, Float> feelings = new HashMap<>();
			for (Ballot.Candidate c : b.candidates) {
				UUID other = c.player ? Citizenship.player(new Ref(c.id, c.name)) : parse(c.id);
				Relationship r = other == null ? null : p.relationships.get(other);
				if (r != null) {
					feelings.put(c.id, r.affinity);
				}
			}
			voters.add(new Ballot.Voter(p.profileId.toString(), feelings));
		}
		Ballot.Count count = b.count(voters, g.leader == null ? null : g.leader.id, g.legitimacy, v.players.citizens.keySet(), random);
		v.players.ballot = null;
		v.players.citizens.values().forEach(c -> c.stands = false);
		data.markDirty();
		if (count.winner() == null) {
			return new Held(null, null, "", 0);
		}
		Ref winner = new Ref(count.winner().id, count.winner().name);
		Ref runner = count.runnerUp() == null ? null : new Ref(count.runnerUp().id, count.runnerUp().name);
		return new Held(winner, runner, count.margin(), count.players());
	}

	@Nullable
	private static UUID parse(String id) {
		try {
			return UUID.fromString(id);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	// ------------------------------------------------------------------ in office

	public static String policy(WorldData data, PlayerEntity player, Governance.Policy policy, float level) {
		Village v = led(data, player.getUuid());
		if (v == null) {
			return "You don't lead a village.";
		}
		Governance g = v.society.governance;
		Office.Change c = v.players.office.policy(policy, g.policy(policy), level, data.calendar.now().seasonIndex());
		if (!c.ok()) {
			return c.message();
		}
		g.setPolicy(policy, c.to());
		g.legitimacy = clamp(g.legitimacy + c.legitimacy());
		String text = g.title() + " " + player.getName().getString() + " " + c.message() + ".";
		v.addChronicle(Views.date(data.calendar.now()) + "  " + text);
		data.markDirty();
		return text + mood(c.legitimacy());
	}

	public static String law(WorldData data, PlayerEntity player, boolean enact, String name) {
		Village v = led(data, player.getUuid());
		if (v == null) {
			return "You don't lead a village.";
		}
		Governance g = v.society.governance;
		String date = Views.date(data.calendar.now());
		String who = g.title() + " " + player.getName().getString();
		if (enact) {
			Governance.Law template = laws(v).stream().filter(l -> l.name.equalsIgnoreCase(name)).findFirst().orElse(null);
			if (template == null) {
				return "There's no such law in " + v.name + "'s tradition. Try: " + String.join(", ", laws(v).stream().map(l -> l.name).toList()) + ".";
			}
			if (g.laws.stream().anyMatch(l -> l.repealed == null && l.name.equalsIgnoreCase(name))) {
				return "\"" + template.name + "\" is already the law.";
			}
			Office.LawChange c = v.players.office.law(data.calendar.now().seasonIndex());
			if (!c.ok()) {
				return c.message();
			}
			Governance.Law law = new Governance.Law();
			law.name = template.name;
			law.text = template.text;
			law.enacted = date;
			law.by = Citizenship.ref(player.getUuid(), player.getName().getString());
			law.why = "made by a citizen who leads the village";
			g.laws.add(law);
			g.legitimacy = clamp(g.legitimacy + c.legitimacy());
			v.addChronicle(date + "  " + who + " made a law: " + law.name + ".");
			data.markDirty();
			return "\"" + law.name + "\" is the law in " + v.name + " now. " + law.text + mood(c.legitimacy());
		}
		Governance.Law law = g.laws.stream().filter(l -> l.repealed == null && l.name.equalsIgnoreCase(name)).findFirst().orElse(null);
		if (law == null) {
			return "There's no law called " + name + " in " + v.name + ". Its laws: "
					+ String.join(", ", g.laws.stream().filter(l -> l.repealed == null).map(l -> l.name).toList()) + ".";
		}
		Office.LawChange c = v.players.office.law(data.calendar.now().seasonIndex());
		if (!c.ok()) {
			return c.message();
		}
		law.repealed = date;
		g.legitimacy = clamp(g.legitimacy + c.legitimacy());
		v.addChronicle(date + "  " + who + " did away with a law: " + law.name + ".");
		data.markDirty();
		return "\"" + law.name + "\" is no longer the law in " + v.name + "." + mood(c.legitimacy());
	}

	public static String resign(WorldData data, PlayerEntity player) {
		Village v = led(data, player.getUuid());
		if (v == null) {
			return "You don't lead a village.";
		}
		String date = Views.date(data.calendar.now());
		v.society.vacate(Citizenship.PLAYER + player.getUuid(), date, "stepped down").forEach(l -> v.addChronicle(date + "  " + l));
		data.markDirty();
		return "You stepped down as " + v.society.governance.title() + " of " + v.name + ".";
	}

	/** The laws a village's culture knows, for a leader to choose from. */
	public static List<Governance.Law> laws(Village v) {
		return CultureRegistry.get(v.cultureId).society().laws;
	}

	@Nullable
	public static Village led(WorldData data, UUID player) {
		for (Village v : data.villages()) {
			if (leads(v, player)) {
				return v;
			}
		}
		return null;
	}

	private static float clamp(float f) {
		return Math.max(0f, Math.min(100f, f));
	}

	private static String mood(float legitimacy) {
		if (legitimacy >= 1) {
			return " People are pleased.";
		}
		if (legitimacy <= -3) {
			return " People grumble.";
		}
		return "";
	}

	// ------------------------------------------------------------------ each day

	/** Each day: ballots go up a week before elections, citizens hear the news, the disgraced lose office and citizenship. */
	public static void daily(MinecraftServer server, WorldData data, Random random) {
		if (!on()) {
			return;
		}
		CalendarInstant now = data.calendar.now();
		long today = VillageLife.dayIndex(now);
		for (Village v : data.villages()) {
			Society s = v.society;
			if (s == null) {
				continue;
			}
			Governance g = s.governance;
			String date = Views.date(now);
			// the disgraced
			for (String id : new ArrayList<>(v.players.citizens.keySet())) {
				UUID p = UUID.fromString(id);
				double score = PlayerLife.score(data, v, p);
				if (score < Reputation.Tier.DISTRUSTED.from) {
					leave(data, p, "was cast out of the village");
				} else if (leads(v, p) && score < Office.TURNED_OUT) {
					s.vacate(g.leader.id, date, "was turned out of office").forEach(l -> v.addChronicle(date + "  " + l));
					data.markDirty();
				}
			}
			if (g.type == GovernmentType.ELECTED_MAYOR && g.nextElection != null && v.players.ballot == null
					&& dayOf(g.nextElection, now) - today <= Ballot.NOTICE_DAYS && dayOf(g.nextElection, now) >= today) {
				open(data, v, now, random);
			}
			if (g.type != GovernmentType.ELECTED_MAYOR && v.players.ballot != null) {
				v.players.ballot = null;
			}
			if (v.players.announce != null) {
				String text = v.players.announce;
				v.players.announce = null;
				for (String id : v.players.citizens.keySet()) {
					ServerPlayerEntity p = server.getPlayerManager().getPlayer(UUID.fromString(id));
					if (p != null) {
						p.sendMessage(Text.literal(text).formatted(Formatting.GOLD), false);
					}
				}
			}
		}
	}

	/** Election results for {@link SocietyLife}: the history line, with the count. */
	public static String result(Held h, String title, @Nullable Ref was) {
		boolean kept = was != null && h.winner() != null && h.winner().id != null && h.winner().id.equals(was.id);
		String margin = h.margin().isEmpty() ? "" : " with " + h.margin();
		if (kept) {
			return h.winner().name + " was re-elected " + title + margin + (h.runnerUp() != null ? ", ahead of " + h.runnerUp().name : "") + ".";
		}
		return h.winner().name + " was elected " + title + margin + (was != null ? ", unseating " + was.name : "") + ".";
	}

}
