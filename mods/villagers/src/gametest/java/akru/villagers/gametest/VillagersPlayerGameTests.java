package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.player.CivicLife;
import akru.villagers.player.PlayerLife;
import akru.villagers.player.Quest;
import akru.villagers.player.Reputation;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.VillageOrigin;
import akru.villagers.village.economy.Good;
import akru.villagers.villager.VillagerHooks;
import akru.villagers.villager.VillagerMind;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.world.Edge;
import akru.villagers.world.Relation;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** In-game tests for players and villages: standing, requests, hand-ins, letters, hunts and word of deeds. */
public class VillagersPlayerGameTests implements FabricGameTest {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	/** A village of {@code n} grown villagers here, with stores, and no requests of their own to get in the way. */
	private static Village village(TestContext ctx, String name, int n, List<VillagerEntity> out) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		BlockPos centre = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		// a batch reuses the plots of earlier ones: forget villages left there
		data.villages().stream().filter(v -> v.center.isWithinDistance(centre, 80)).map(v -> v.id).toList().forEach(data::removeVillage);
		Village v = data.newVillage();
		v.name = name;
		v.cultureId = CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = centre;
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		for (int i = 0; i < n; i++) {
			VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(1 + i, 2, 1));
			VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
			Village old = data.village(p.villageId);
			if (old != null) {
				old.members.remove(p.profileId);
			}
			p.villageId = v.id;
			p.birth = data.calendar.now().minusSeasons(10 + i);
			if (!p.hasMind()) {
				VillagerMind.initialize(p, CultureRegistry.get(v.cultureId), List.of(), new Random(i), 1, data.calendar.now());
			}
			p.goals.request = null;
			v.members.add(p.profileId);
			out.add(e);
		}
		SocietyLife.found(data, v);
		VillageLife.ensure(ctx.getWorld().getServer(), data, v);
		return v;
	}

	/** A village elsewhere on the map, with no one in it. */
	private static Village far(TestContext ctx, String name) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = name;
		v.cultureId = CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4)).add(0, 0, -7000);
		v.origin = VillageOrigin.PLAYER_BUILT;
		return v;
	}

	/** A known, easy way between two villages (a day's walk). */
	private static void road(WorldData data, Village a, Village b) {
		Edge e = new Edge();
		e.a = Math.min(a.id, b.id);
		e.b = Math.max(a.id, b.id);
		e.distance = 300;
		e.cost = 300;
		e.passable = true;
		e.known = true;
		e.route = "overland";
		data.world.edges.add(e);
		data.world.reindex();
	}

	private static FakePlayer player(TestContext ctx) {
		FakePlayer p = FakePlayer.get(ctx.getWorld(), new GameProfile(UUID.randomUUID(), "Tester"));
		p.getInventory().clear();
		return p;
	}

	private static int count(FakePlayer p, net.minecraft.item.Item item) {
		return p.getInventory().count(item);
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_supply")
	public void aHungryVillageAsksForGrainAndPaysForIt(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerEntity> people = new ArrayList<>();
		Village v = village(ctx, "Hungerby", 3, people);
		v.economy.stock.clear();
		v.economy.demand.clear();
		v.economy.demand.put(Good.GRAIN, 4.0);
		v.economy.add(Good.GRAIN, 8);
		v.economy.treasury = 40;
		v.players.planned = -1000;
		PlayerLife.requests(ctx.getWorld().getServer(), data, v);
		Quest q = v.players.quests.stream().filter(x -> x.kind == Quest.Kind.SUPPLY && x.good == Good.GRAIN).findFirst().orElse(null);
		check(q != null, "a request for grain: " + v.players.quests.stream().map(x -> x.title).toList());
		FakePlayer alex = player(ctx);
		alex.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.WHEAT, 64));
		alex.setSneaking(true);
		ActionResult r = VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND);
		check(r == ActionResult.SUCCESS, "handed in: " + r);
		check(q.complete(), "all " + q.count + " taken: " + q.done);
		check(alex.getMainHandStack().getCount() == 64 - q.count, "only what was wanted: " + alex.getMainHandStack().getCount());
		check(Math.abs(v.economy.stock(Good.GRAIN) - (8 + q.count)) < 1e-6, "into the stores: " + v.economy.stock(Good.GRAIN));
		check(count(alex, Items.EMERALD) == q.reward && q.reward > 0, "paid " + q.reward + ": " + count(alex, Items.EMERALD));
		check(Math.abs(v.economy.treasury - (40 - q.reward)) < 1e-6, "out of the treasury");
		check(PlayerLife.score(data, v, alex.getUuid()) > 5, "and remembered: " + PlayerLife.score(data, v, alex.getUuid()));
		PlayerLife.requests(ctx.getWorld().getServer(), data, v);
		check(v.players.quests.stream().noneMatch(x -> x == q), "a done request comes down");
		check(v.chronicle.stream().anyMatch(l -> l.contains("Tester")), "naming who helped");
		data.removeVillage(v.id);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_hated")
	public void nobodyTradesWithAHatedPlayer(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerEntity> people = new ArrayList<>();
		Village v = village(ctx, "Grudgeby", 2, people);
		FakePlayer alex = player(ctx);
		alex.setSneaking(false);
		check(VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND) == ActionResult.PASS, "a stranger can trade");
		PlayerLife.deed(data, v, alex.getUuid(), "Tester", "Killed someone", Reputation.KILLED_VILLAGER);
		PlayerLife.deed(data, v, alex.getUuid(), "Tester", "Killed someone else", Reputation.KILLED_VILLAGER);
		check(PlayerLife.tier(data, v, alex.getUuid()) == Reputation.Tier.HATED, "two killings: hated (" + PlayerLife.score(data, v, alex.getUuid()) + ")");
		check(VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND) == ActionResult.FAIL, "and refused");
		check(v.chronicle.stream().anyMatch(l -> l.contains("Tester killed someone")), "killings go in the chronicle");
		data.removeVillage(v.id);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_letter")
	public void aLetterOfPeaceIsCarriedAndHelps(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerEntity> people = new ArrayList<>();
		Village home = village(ctx, "Sendby", 2, people);
		Village there = far(ctx, "Farholm");
		List<VillagerEntity> theirs = new ArrayList<>();
		// their people are spawned here for the test, but belong to Farholm
		for (int i = 0; i < 1; i++) {
			VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(6, 2, 6));
			VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
			Village old = data.village(p.villageId);
			if (old != null) {
				old.members.remove(p.profileId);
			}
			p.villageId = there.id;
			p.goals.request = null;
			there.members.add(p.profileId);
			theirs.add(e);
		}
		road(data, home, there);
		Relation rel = data.world.relationOrNew(home.id, there.id, "1Sp1");
		rel.status = Relation.Status.TENSION;
		rel.opinion = -30;
		home.economy.treasury = 40;
		home.players.planned = -1000;
		try {
			PlayerLife.requests(ctx.getWorld().getServer(), data, home);
			Quest q = home.players.quests.stream().filter(x -> x.kind == Quest.Kind.LETTER).findFirst().orElse(null);
			check(q != null && q.peace && q.to == there.id, "a letter of peace to Farholm: " + home.players.quests.stream().map(x -> x.title).toList());
			FakePlayer alex = player(ctx);
			alex.setSneaking(true);
			alex.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
			VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND);
			check(count(alex, Items.WRITTEN_BOOK) == 1 && "Tester".equals(q.carrierName), "they hand over the letter");
			int slot = -1;
			for (int i = 0; i < alex.getInventory().size(); i++) {
				if (alex.getInventory().getStack(i).isOf(Items.WRITTEN_BOOK)) {
					slot = i;
				}
			}
			ItemStack letter = alex.getInventory().getStack(slot);
			check(PlayerLife.isLetterFor(letter, there) && !PlayerLife.isLetterFor(letter, home), "addressed to Farholm");
			if (slot != alex.getInventory().selectedSlot) {
				alex.setStackInHand(Hand.MAIN_HAND, letter.copy());
				alex.getInventory().removeStack(slot);
			}
			VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND);
			check(alex.getMainHandStack().isOf(Items.WRITTEN_BOOK), "Sendby won't take its own letter back");
			check(PlayerLife.isLetterFor(alex.getMainHandStack(), there), "and it's still the letter");
			VillagerHooks.onInteract(alex, theirs.get(0), Hand.MAIN_HAND);
			check(count(alex, Items.WRITTEN_BOOK) == 0, "Farholm takes it");
			check(q.complete(), "the letter's delivered");
			check(rel.opinion == -30 + 12, "opinion rose: " + rel.opinion);
			check(count(alex, Items.EMERALD) == q.reward, "paid by Sendby");
			check(PlayerLife.score(data, home, alex.getUuid()) > 0 && PlayerLife.score(data, there, alex.getUuid()) > 0, "both remember it kindly");
			check(rel.memories.stream().anyMatch(m -> m.text.contains("letter of peace")), "and Farholm remembers the letter");
		} finally {
			data.world.edges.removeIf(e -> e.a == Math.min(home.id, there.id) && e.b == Math.max(home.id, there.id));
			data.world.reindex();
			data.removeVillage(home.id);
			data.removeVillage(there.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_word")
	public void wordOfAKillingReachesTheNeighbours(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village here = village(ctx, "Bloodby", 1, new ArrayList<>());
		Village there = far(ctx, "Hearwell");
		road(data, here, there);
		UUID alex = UUID.randomUUID();
		try {
			PlayerLife.deed(data, here, alex, "Tester", "Killed Edda", Reputation.KILLED_VILLAGER);
			check(data.world.word.stream().anyMatch(w -> w.village == there.id && w.player.equals(alex)), "word sets out");
			check(there.players.standing.get(alex.toString()) == null, "not there yet");
			for (int d = 0; d < 3; d++) {
				data.calendar.advanceDays(1, akru.villagers.core.VillagersConfig.get().seasonLengthDays, (a, b) -> {
				});
				PlayerLife.daily(ctx.getWorld().getServer(), data);
			}
			var s = there.players.standing.get(alex.toString());
			check(s != null && s.deeds.stream().anyMatch(x -> x.heard && x.weight == Reputation.KILLED_VILLAGER / 2), "Hearwell heard, at half weight");
			check(s.deeds.get(0).text.contains("Bloodby"), "and where: " + s.deeds.get(0).text);
			check(PlayerLife.score(data, there, alex) < 0, "they think less of the killer");
		} finally {
			data.world.edges.removeIf(e -> e.a == Math.min(here.id, there.id) && e.b == Math.max(here.id, there.id));
			data.world.reindex();
			data.world.word.removeIf(w -> w.player.equals(alex));
			data.removeVillage(here.id);
			data.removeVillage(there.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_hunt")
	public void aHuntCountsMonstersKilledNearTheVillage(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = village(ctx, "Huntby", 1, new ArrayList<>());
		Quest q = new Quest();
		q.id = 1;
		q.kind = Quest.Kind.HUNT;
		q.count = 3;
		q.reward = 3;
		q.expires = Long.MAX_VALUE;
		v.players.quests.add(q);
		v.economy.treasury = 10;
		FakePlayer alex = player(ctx);
		// one killed for real, the rest counted straight
		ZombieEntity z = ctx.spawnEntity(EntityType.ZOMBIE, new BlockPos(4, 2, 6));
		z.damage(ctx.getWorld().getDamageSources().playerAttack(alex), 1000f);
		check(q.done == 1, "a zombie killed in the village counts: " + q.done);
		String dim = ctx.getWorld().getRegistryKey().getValue().toString();
		PlayerLife.killedMonster(data, alex, dim, v.center);
		PlayerLife.killedMonster(data, alex, dim, v.center);
		check(q.complete() && count(alex, Items.EMERALD) == 3, "the hunt's done and paid: " + q.done + ", " + count(alex, Items.EMERALD));
		PlayerLife.killedMonster(data, alex, dim, v.center.add(5000, 0, 0));
		check(q.done == 3, "far from any village, nothing");
		check(PlayerLife.score(data, v, alex.getUuid()) > 0, "defending the village is remembered");
		data.removeVillage(v.id);
		ctx.complete();
	}

	private static void run(TestContext ctx, net.minecraft.server.command.ServerCommandSource source, String cmd) {
		try {
			check(ctx.getWorld().getServer().getCommandManager().getDispatcher().execute(cmd, source) == 1, "ran: " + cmd);
		} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new GameTestException(cmd + ": " + e.getMessage());
		}
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_citizen")
	public void aCitizenStandsWinsAndLeads(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		List<VillagerEntity> people = new ArrayList<>();
		Village v = village(ctx, "Voteby", 8, people);
		var op = server.getCommandSource().withSilent();
		String me = "villagers edit " + v.id + " ";
		FakePlayer alex = player(ctx);
		var mine = alex.getCommandSource().withSilent();
		try {
			run(ctx, op, me + "government elected_mayor");
			check(v.society.governance.type == akru.villagers.village.society.GovernmentType.ELECTED_MAYOR, "elections now");
			// living there: once a day, however often you're seen
			CivicLife.present(data, v, alex);
			CivicLife.present(data, v, alex);
			check(v.players.standing.get(alex.getUuidAsString()).days == 1, "a day counts once");
			PlayerLife.deed(data, v, alex.getUuid(), "Tester", "Helped a lot", 30);
			check(!CivicLife.verdict(data, v, alex.getUuid()).ok() && CivicLife.verdict(data, v, alex.getUuid()).reason().contains("more day"),
					"not after one day: " + CivicLife.verdict(data, v, alex.getUuid()).reason());
			v.players.standing.get(alex.getUuidAsString()).days = 30;
			String welcome = CivicLife.apply(data, v, alex);
			check(v.players.citizens.containsKey(alex.getUuidAsString()), "a citizen: " + welcome);
			check(PlayerLife.belonging(data, v, alex.getUuid()) == akru.villagers.player.Citizenship.BELONGING, "and counted as one of them");
			// standing for office: liked by all, honoured by the village
			check(CivicLife.stand(data, alex, true).contains("don't know you well enough") || PlayerLife.score(data, v, alex.getUuid()) >= CivicLife.TO_STAND,
					"only a friend may stand");
			PlayerLife.deed(data, v, alex.getUuid(), "Tester", "Saved the harvest", 60);
			for (VillagerEntity e : people) {
				var r = data.profileByEntity(e.getUuid()).relationships.getOrCreate(alex.getUuid(), "Tester");
				r.affinity = 100;
				r.familiarity = 50;
			}
			check(CivicLife.stand(data, alex, true).startsWith("You'll stand"), "stands");
			run(ctx, op, me + "election open");
			check(v.players.ballot != null && v.players.ballot.stands("player:" + alex.getUuid()), "on the ballot: "
					+ (v.players.ballot == null ? "none" : v.players.ballot.candidates.stream().map(c -> c.name).toList()));
			check(v.players.ballot.candidates.stream().filter(c -> !c.player).count() >= 1, "with villagers too");
			run(ctx, mine, "villagers vote Tester");
			check(("player:" + alex.getUuid()).equals(v.players.ballot.votes.get(alex.getUuidAsString())), "voted");
			run(ctx, op, me + "election hold");
			check(alex.getUuid().equals(akru.villagers.player.Citizenship.player(v.society.governance.leader)),
					"elected: " + v.society.governance.leader + " / " + v.chronicle.subList(Math.max(0, v.chronicle.size() - 3), v.chronicle.size()));
			check(v.players.ballot == null, "the ballot's counted");
			check(v.chronicle.stream().anyMatch(l -> l.contains("Tester was elected " + v.society.governance.title()) && l.contains("votes")), "the count in the chronicle: " + v.chronicle);
			check(v.society.events.stream().anyMatch(e -> e.title.contains("Tester was elected")), "and in the village's history");
			// in office
			float levy = v.society.governance.policy(akru.villagers.village.society.Governance.Policy.TAXES);
			float trust = v.society.governance.legitimacy;
			run(ctx, mine, "villagers office policy taxes 100");
			float raised = v.society.governance.policy(akru.villagers.village.society.Governance.Policy.TAXES);
			check(Math.abs(raised - Math.min(100, levy + akru.villagers.player.Office.MAX_STEP)) < 0.01, "the levy rose a step: " + levy + " -> " + raised);
			check(v.society.governance.legitimacy < trust, "and people grumble");
			run(ctx, mine, "villagers office policy taxes 0");
			check(v.society.governance.policy(akru.villagers.village.society.Governance.Policy.TAXES) == raised, "only once a season");
			var laws = CivicLife.laws(v);
			if (!laws.isEmpty()) {
				run(ctx, mine, "villagers office law enact " + laws.get(0).name);
				check(v.society.governance.laws.stream().anyMatch(l -> l.name.equals(laws.get(0).name) && l.repealed == null
						&& akru.villagers.player.Citizenship.isPlayer(l.by)), "a law made by the mayor");
			}
			// the village's own leadership step leaves a sitting citizen alone
			akru.villagers.village.SocietyLife.daily(data);
			check(alex.getUuid().equals(akru.villagers.player.Citizenship.player(v.society.governance.leader)), "still in office the next day");
			run(ctx, mine, "villagers citizenship leave");
			check(v.society.governance.leader == null || !akru.villagers.player.Citizenship.isPlayer(v.society.governance.leader), "leaving the village leaves office");
			check(!v.players.citizens.containsKey(alex.getUuidAsString()), "and the roll");
		} finally {
			data.removeVillage(v.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_enemy")
	public void aCitizenOfTheEnemyIsDistrusted(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village here = village(ctx, "Warby", 1, new ArrayList<>());
		Village there = far(ctx, "Foeholm");
		UUID alex = UUID.randomUUID();
		try {
			there.players.citizens.put(alex.toString(), new akru.villagers.player.VillagePlayers.Citizen("Tester", "1Sp1"));
			check(PlayerLife.score(data, here, alex) == 0, "strangers at first");
			Relation rel = data.world.relationOrNew(here.id, there.id, "1Sp1");
			rel.status = Relation.Status.WAR;
			check(PlayerLife.score(data, here, alex) == akru.villagers.player.Citizenship.AT_WAR, "one of the enemy: " + PlayerLife.score(data, here, alex));
			check(PlayerLife.tier(data, here, alex) == Reputation.Tier.DISTRUSTED, "distrusted");
			check(PlayerLife.score(data, there, alex) == akru.villagers.player.Citizenship.BELONGING, "but at home, one of us");
			check(CivicLife.verdict(data, here, alex).reason().contains("at war with Foeholm"), "and can't change sides in wartime");
		} finally {
			data.world.relations.removeIf(r -> (r.a == here.id && r.b == there.id) || (r.a == there.id && r.b == here.id));
			data.removeVillage(here.id);
			data.removeVillage(there.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_disaster")
	public void aFireBringsHelpAndAReliefRequest(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		List<VillagerEntity> people = new ArrayList<>();
		Village v = village(ctx, "Ashfall", 3, people);
		Village friend = far(ctx, "Kindwell");
		road(data, v, friend);
		Relation rel = data.world.relationOrNew(v.id, friend.id, "1Sp1");
		rel.status = Relation.Status.PEACE;
		rel.opinion = 60;
		friend.economy = new akru.villagers.village.economy.Economy();
		friend.economy.add(Good.WOOD, 300);
		friend.economy.demand.put(Good.WOOD, 2.0);
		v.economy.stock.clear();
		v.economy.demand.clear();
		v.economy.add(Good.WOOD, 50);
		v.economy.demand.put(Good.WOOD, 3.0);
		v.economy.add(Good.GRAIN, 200);
		v.economy.demand.put(Good.GRAIN, 3.0);
		v.economy.treasury = 40;
		VillagerProfile p0 = data.profileByEntity(people.get(0).getUuid());
		float security = p0.needs.get(akru.villagers.villager.needs.Need.SECURITY);
		try {
			run(ctx, server.getCommandSource().withSilent(), "villagers edit " + v.id + " disaster strike fire 100");
			check(v.economy.stock(Good.WOOD) < 50 + 40, "the fire burned wood (then help came): " + v.economy.stock(Good.WOOD));
			check(friend.economy.stock(Good.WOOD) < 300, "Kindwell sent wood");
			check(rel.opinion > 60 && rel.memories.stream().anyMatch(m -> m.text.contains("sent help after the fire")), "and is remembered for it");
			check(v.chronicle.stream().anyMatch(l -> l.contains("fire struck Ashfall")), "the chronicle: " + v.chronicle);
			check(v.chronicle.stream().anyMatch(l -> l.contains("Kindwell sent help")), "names who helped");
			check(v.society.events.stream().anyMatch(e -> e.kind == akru.villagers.village.society.HistoricalEvent.Kind.FIRE), "in the village's history");
			check(p0.needs.get(akru.villagers.villager.needs.Need.SECURITY) < security, "people are shaken");
			check(v.disasters.isEmpty(), "a fire is over the day it happens");
			PlayerLife.requests(server, data, v);
			check(v.players.quests.isEmpty() || v.players.quests.stream().noneMatch(q -> q.relief), "no relief once it's over");
			// a drought lasts, weighs on the economy and asks for relief
			run(ctx, server.getCommandSource().withSilent(), "villagers edit " + v.id + " disaster strike drought 80");
			check(v.disasters.size() == 1 && v.disasters.get(0).kind == akru.villagers.village.disaster.Disaster.Kind.DROUGHT, "a drought under way");
			check(akru.villagers.village.disaster.DisasterLife.hardship(v).yield(Good.GRAIN) < 1, "the land gives less");
			v.economy.take(Good.GRAIN, 180);
			PlayerLife.requests(server, data, v);
			check(v.players.quests.stream().anyMatch(q -> q.relief && q.title.contains("after the drought")), "relief asked for: "
					+ v.players.quests.stream().map(q -> q.title).toList());
			// rolled for by the village's own day, too
			var config = akru.villagers.core.VillagersConfig.get();
			double rate = config.disasterRate;
			config.disasterRate = 1e9;
			try {
				akru.villagers.village.disaster.DisasterLife.daily(server, data, v, akru.villagers.village.SocietyLife.living(data, v), new Random(3));
			} finally {
				config.disasterRate = rate;
			}
			check(v.disasters.size() == 2 || v.chronicle.stream().filter(l -> l.contains("struck Ashfall")).count() >= 3, "the day brings another: " + v.disasters.size());
			run(ctx, server.getCommandSource().withSilent(), "villagers edit " + v.id + " disaster end");
			check(v.disasters.isEmpty(), "and ops can end them");
		} finally {
			data.world.edges.removeIf(e -> e.a == Math.min(v.id, friend.id) && e.b == Math.max(v.id, friend.id));
			data.world.reindex();
			data.removeVillage(v.id);
			data.removeVillage(friend.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_justice")
	public void wrongdoersAreFinedAndOutlawsHunted(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		List<VillagerEntity> people = new ArrayList<>();
		Village v = village(ctx, "Lawby", 3, people);
		v.origin = VillageOrigin.VANILLA;
		v.economy.treasury = 10;
		FakePlayer alex = player(ctx);
		try {
			// breaking a bed in plain view
			BlockPos bed = ctx.getAbsolutePos(new BlockPos(2, 2, 3));
			ctx.getWorld().setBlockState(bed, net.minecraft.block.Blocks.RED_BED.getDefaultState());
			akru.villagers.village.justice.JusticeLife.blockBroken(ctx.getWorld(), alex, bed, ctx.getWorld().getBlockState(bed), null);
			var w = v.justice.of(alex.getUuidAsString());
			check(w != null && w.owed > 0 && !w.outlaw, "fined for vandalism: " + (w == null ? "nothing" : w.owed));
			int owed = w.owed;
			akru.villagers.village.justice.JusticeLife.blockBroken(ctx.getWorld(), alex, bed, ctx.getWorld().getBlockState(bed), null);
			check(w.owed == owed, "one charge a day for the same thing");
			// paying by handing over emeralds
			alex.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.EMERALD, owed + 2));
			alex.setSneaking(true);
			VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND);
			check(w.owed == 0 && count(alex, Items.EMERALD) == 2, "paid: owed " + w.owed + ", left " + count(alex, Items.EMERALD));
			check(v.economy.treasury == 10 + owed, "into the treasury");
			// a killing: outlawed, golems turn, no trade
			IronGolemEntity golem = ctx.spawnEntity(EntityType.IRON_GOLEM, new BlockPos(6, 2, 6));
			akru.villagers.village.justice.JusticeLife.offence(server, data, v, alex.getUuid(), "Tester", akru.villagers.village.justice.Justice.Offence.MURDER,
					"killed someone");
			check(akru.villagers.village.justice.JusticeLife.outlaw(v, alex.getUuid()), "an outlaw");
			check(v.chronicle.stream().anyMatch(l -> l.contains("Tester was declared an outlaw")), "proclaimed");
			alex.setSneaking(false);
			alex.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
			check(VillagerHooks.onInteract(alex, people.get(0), Hand.MAIN_HAND) == ActionResult.FAIL, "nobody deals with an outlaw");
			alex.setPosition(golem.getX() + 2, golem.getY(), golem.getZ());
			akru.villagers.village.justice.JusticeLife.guard(server, data, alex, v);
			check(golem.getTarget() == alex, "the golem goes for them");
			// pardon by paying the price
			int price = v.justice.of(alex.getUuidAsString()).owed;
			alex.getInventory().insertStack(new ItemStack(Items.EMERALD, Math.min(64, price)));
			if (price > 64) {
				alex.getInventory().insertStack(new ItemStack(Items.EMERALD, price - 64));
			}
			String said = akru.villagers.village.justice.JusticeLife.pay(data, v, alex);
			check(!akru.villagers.village.justice.JusticeLife.outlaw(v, alex.getUuid()), "paid in full, pardoned: " + said);
			check(v.justice.cases.size() >= 3, "every case on record: " + v.justice.cases);
		} finally {
			data.removeVillage(v.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_justice_felling")
	public void forestLawGuardsTheTrees(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = village(ctx, "Pineby", 1, new ArrayList<>());
		FakePlayer alex = player(ctx);
		try {
			BlockPos log = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
			ctx.getWorld().setBlockState(log, net.minecraft.block.Blocks.OAK_LOG.getDefaultState());
			akru.villagers.village.justice.JusticeLife.blockBroken(ctx.getWorld(), alex, log, ctx.getWorld().getBlockState(log), null);
			check(v.justice.of(alex.getUuidAsString()) == null, "no forest law, no offence");
			var law = new akru.villagers.village.society.Governance.Law();
			law.name = "Forest Law";
			law.text = "The woods are the village's.";
			v.society.governance.laws.add(law);
			akru.villagers.village.justice.JusticeLife.blockBroken(ctx.getWorld(), alex, log, ctx.getWorld().getBlockState(log), null);
			var w = v.justice.of(alex.getUuidAsString());
			check(w != null && w.owed == 0 && w.priors == 1, "under the forest law, a warning first");
		} finally {
			data.removeVillage(v.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_player_press")
	public void theNoticeBoardPrintsTheNewsTheChronicleAndTheRealmsNotes(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = village(ctx, "Printholm", 2, new ArrayList<>());
		Village other = village(ctx, "Farholm", 1, new ArrayList<>());
		v.addChronicle("1 Spring, Year 1  A new house was finished.");
		v.economy.treasury = 5;
		FakePlayer alex = player(ctx);
		java.util.function.Function<ItemStack, String> use = st -> {
			alex.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, st);
			return akru.villagers.village.press.PressLife.use(data, v, alex);
		};
		// the news sheet, for a sheet of paper
		check(use.apply(new ItemStack(Items.PAPER, 3)) != null, "printed the news");
		check(alex.getMainHandStack().getCount() == 2, "for one sheet of paper");
		ItemStack paper = findStack(alex, s -> s.hasNbt() && s.getNbt().getString("title").contains("Printholm"));
		check(paper != null, "the village's paper");
		check(paper.getNbt().getList("pages", 8).toString().contains("A new house was finished"), "with the news from home");
		// the chronicle, for a book; the treaties, for a book and quill
		check(use.apply(new ItemStack(Items.BOOK)) != null && findStack(alex, s -> s.isOf(Items.WRITTEN_BOOK)
				&& s.getNbt().getString("title").equals("The Chronicle of Printholm")) != null, "the chronicle");
		check(use.apply(new ItemStack(Items.WRITABLE_BOOK)) != null && findStack(alex, s -> s.isOf(Items.WRITTEN_BOOK)
				&& s.getNbt().getString("title").startsWith("Treaties of")) != null, "the treaties");
		check(use.apply(new ItemStack(Items.STICK)) == null, "nothing for a stick");
		// no notes outside a realm
		check(use.apply(new ItemStack(Items.EMERALD, 4)) == null, "no realm, no notes");
		akru.villagers.world.Kingdom k = new akru.villagers.world.Kingdom();
		k.id = 900 + v.id;
		k.name = "Kingdom of Printholm";
		k.capital = v.id;
		k.members = new ArrayList<>(List.of(v.id));
		k.coin = "Printholm crowns";
		data.world.kingdoms.add(k);
		try {
			String said = use.apply(new ItemStack(Items.EMERALD, 4));
			check(said != null && said.contains("4 Printholm crowns"), "changed for notes: " + said);
			check(v.economy.treasury == 9, "the emeralds go to the treasury: " + v.economy.treasury);
			ItemStack notes = findStack(alex, s -> s.getSubNbt(akru.villagers.village.press.PressLife.NOTE) != null);
			check(notes != null && notes.getCount() == 4, "four notes");
			ItemStack two = notes.copy();
			two.setCount(2);
			notes.decrement(2);
			said = use.apply(two);
			check(said != null && said.contains("Paid out 2"), "notes paid out: " + said);
			check(count(alex, Items.EMERALD) == 2 && v.economy.treasury == 7, "two emeralds back");
			// another village, outside the realm, won't take them
			ItemStack rest = notes.copy();
			alex.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, rest);
			said = akru.villagers.village.press.PressLife.use(data, other, alex);
			check(said != null && said.contains("don't take"), "refused outside the realm: " + said);
			// and when the realm's gone, they're worth nothing
			data.world.kingdoms.remove(k);
			said = use.apply(rest);
			check(said != null && said.contains("no more"), "a fallen realm's notes: " + said);
		} finally {
			data.world.kingdoms.remove(k);
		}
		ctx.complete();
	}

	private static ItemStack findStack(FakePlayer p, java.util.function.Predicate<ItemStack> what) {
		for (int i = 0; i < p.getInventory().size(); i++) {
			ItemStack s = p.getInventory().getStack(i);
			if (!s.isEmpty() && what.test(s)) {
				return s;
			}
		}
		return null;
	}
}
