package akru.villagers.player;

import akru.villagers.core.WorldData;
import akru.villagers.net.ViewModel;
import akru.villagers.village.Village;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.society.Organization;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Requests and Standing tabs of the village screen and the notice board. */
public final class PlayerViews {
	private PlayerViews() {
	}

	public static void requestsTab(ViewModel vm, Village v, WorldData data) {
		vm.tab("Requests");
		List<Quest> open = v.players.quests.stream().filter(q -> !q.complete()).toList();
		if (open.isEmpty()) {
			vm.text(v.name + " isn't asking for anything just now.");
		}
		for (Quest q : open) {
			vm.header(q.title);
			vm.text(q.reason);
			if (q.good != null) {
				vm.kv("Wanted", q.remaining() + " " + q.good.displayName().toLowerCase() + " (" + PlayerLife.examples(q.good) + ")");
			}
			vm.kv("Progress", q.progress());
			vm.kv("Posted", q.posted + ", open " + Math.max(0, q.expires - PlayerLife.today(data)) + " more days");
			if (!q.helpers.isEmpty()) {
				vm.kv("Helped by", PlayerLife.names(v, q));
			}
		}
		vm.header("How to help");
		boolean board = v.building(BuildingKind.NOTICE_BOARD) != null;
		vm.text("Sneak and right-click any villager here" + (board ? " (or the notice board)" : "") + " with the goods in your hand. Payment comes from the village treasury as you deliver.");
		vm.text("For a letter, sneak and right-click someone here with an empty hand to take it, then give it to anyone in the village it's for.");
		vm.text("Hunts count monsters you kill near the village.");
	}

	public static void standingTab(ViewModel vm, Village v, WorldData data, @Nullable UUID viewer) {
		vm.tab("Standing");
		long today = PlayerLife.today(data);
		if (viewer != null) {
			double score = PlayerLife.score(data, v, viewer);
			Reputation.Tier tier = Reputation.Tier.of(score);
			vm.header("You");
			vm.kv("Standing", tier.displayName() + " (" + Math.round(score) + ")" + (tier == Reputation.Tier.HONOURED ? " · a Friend of " + v.name : ""));
			vm.kv("Prices", tier.priceFactor() == 0 ? "as usual" : (tier.priceFactor() < 0 ? "lower" : "higher") + " for you"
					+ (tier.trades() ? "" : " (nobody will trade with you)"));
			List<Float> feelings = PlayerLife.feelings(data, v, viewer);
			vm.kv("People who know you", feelings.isEmpty() ? "nobody yet"
					: feelings.size() + ", feeling " + Math.round(feelings.stream().mapToDouble(Float::doubleValue).average().orElse(0)) + " towards you on average");
			Standing s = v.players.standing.get(viewer.toString());
			if (s != null && !s.deeds.isEmpty()) {
				vm.header("What " + v.name + " remembers");
				for (Standing.Deed d : s.notable(today, 12)) {
					vm.kv(d.date, d.text + " (" + (d.weight > 0 ? "+" : "") + Math.round(d.weight * Standing.fade(today - d.day)) + ")");
				}
			}
			if (v.society != null && !v.society.organizations.isEmpty()) {
				vm.header("Guilds and factions");
				for (Organization o : v.society.organizations) {
					Double f = PlayerLife.organisation(data, o, viewer);
					vm.kv(o.name, f == null ? "don't know you" : Reputation.Tier.of(f).displayName() + " (" + Math.round(f) + ")");
				}
			}
		}
		if (viewer != null) {
			var w = v.justice.of(viewer.toString());
			if (w != null && (w.owed > 0 || w.outlaw)) {
				vm.header("Justice");
				vm.kv("You owe", w.owed + " emeralds" + (w.outlaw ? " (you're an outlaw here)" : ", within "
						+ Math.max(0, w.due - PlayerLife.today(data)) + " days or be outlawed"));
				vm.text("Pay with /villagers justice pay while you're here, or hand emeralds to anyone here.");
				for (int i = Math.max(0, w.record.size() - 5); i < w.record.size(); i++) {
					vm.text(w.record.get(i));
				}
			}
		}
		civic(vm, v, data, viewer);
		List<Map.Entry<String, Standing>> others = new ArrayList<>(v.players.standing.entrySet());
		others.removeIf(e -> viewer != null && e.getKey().equals(viewer.toString()));
		if (!others.isEmpty()) {
			vm.header("Other travellers");
			for (Map.Entry<String, Standing> e : others) {
				try {
					double score = PlayerLife.score(data, v, UUID.fromString(e.getKey()));
					vm.kv(e.getValue().name, Reputation.Tier.of(score).displayName() + " (" + Math.round(score) + ")");
				} catch (IllegalArgumentException ignored) {
					// not a player id
				}
			}
		}
		if (viewer == null && others.isEmpty()) {
			vm.text("No traveller has made a name here yet.");
		}
	}

	/** Citizenship: whether the viewer belongs or could, the village's citizens, and its coming election. */
	static void civic(ViewModel vm, Village v, WorldData data, @Nullable UUID viewer) {
		if (!CivicLife.on()) {
			return;
		}
		vm.header("Citizenship");
		if (viewer != null) {
			if (v.players.citizens.containsKey(viewer.toString())) {
				vm.kv("You", "a citizen since " + v.players.citizens.get(viewer.toString()).since + (CivicLife.leads(v, viewer)
						? ", and " + v.society.governance.title() + " (/villagers office)" : ""));
			} else {
				Citizenship.Rules r = CivicLife.rules(v);
				Standing s = v.players.standing.get(viewer.toString());
				vm.kv("Newcomers", "live here " + r.days() + " days and be " + Reputation.Tier.of(r.standing()).displayName().toLowerCase() + " here");
				vm.kv("You", (s == null ? 0 : s.days) + " day" + (s != null && s.days == 1 ? "" : "s") + " here so far");
				Citizenship.Verdict verdict = CivicLife.verdict(data, v, viewer);
				vm.text(verdict.ok() ? "You can become a citizen: /villagers citizenship apply (while you're here)." : verdict.reason());
				if (!r.note().isEmpty()) {
					vm.text(r.note());
				}
			}
		}
		if (!v.players.citizens.isEmpty()) {
			vm.kv("Citizens", String.join(", ", v.players.citizens.values().stream().map(c -> c.name).toList()));
		}
		Ballot b = v.players.ballot;
		if (b != null) {
			vm.header("Election on " + b.date);
			for (Ballot.Candidate c : b.candidates) {
				vm.kv(c.name, c.player ? "a citizen" : "of the village");
			}
			if (viewer != null && b.votes.containsKey(viewer.toString()) && b.candidate(b.votes.get(viewer.toString())) != null) {
				vm.text("You voted for " + b.candidate(b.votes.get(viewer.toString())).name + ".");
			} else if (viewer != null && v.players.citizens.containsKey(viewer.toString())) {
				vm.text("Vote with /villagers vote <name>.");
			}
		} else if (v.society != null && v.society.governance.type == akru.villagers.village.society.GovernmentType.ELECTED_MAYOR
				&& v.society.governance.nextElection != null) {
			vm.kv("Next election", v.society.governance.nextElection + " (candidates are named " + Ballot.NOTICE_DAYS + " days before)");
		}
	}
}
