package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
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
}
