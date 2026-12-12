package akru.villagers.village.justice;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.player.CivicLife;
import akru.villagers.player.PlayerLife;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.SocietyUpkeep;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.VillageOrigin;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Laws;
import akru.villagers.village.society.Organization;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.social.Relationship;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The game side of crime and justice: players' offences in a village (seen by its people) and the
 * sentences its government passes, fines paid or left to make outlaws, iron golems turning on
 * outlaws, and the village's own people stealing and brawling, caught or not, and punished in their
 * government's way. The rules are in {@link Justice} and {@link Laws}.
 */
public final class JusticeLife {
	/** Villagers this close (who can see) witness what a player does. */
	public static final double WITNESS_RANGE = 16;

	/** Player id + village + offence -> day last charged, so one day's damage is one offence. */
	private static final Map<String, Long> charged = new HashMap<>();

	private JusticeLife() {
	}

	public static boolean on() {
		return VillagersConfig.get().justice;
	}

	public static Laws laws(Village v) {
		return v.society == null ? Laws.NONE : Laws.of(v.society.governance.laws);
	}

	static GovernmentType government(Village v) {
		return v.society == null ? GovernmentType.ELDER_COUNCIL : v.society.governance.type;
	}

	// ------------------------------------------------------------------ players

	/**
	 * A player did wrong in {@code v}: the village passes sentence (once a day per kind of offence).
	 * Returns the sentence, or null if nothing was done.
	 */
	@Nullable
	public static Justice.Sentence offence(MinecraftServer server, WorldData data, Village v, UUID player, String name, Justice.Offence o, String what) {
		if (!on() || v == null) {
			return null;
		}
		long today = VillageLife.dayIndex(data.calendar.now());
		String key = player + ":" + v.id + ":" + o;
		Long last = charged.get(key);
		if (last != null && last == today && o != Justice.Offence.MURDER) {
			return null;
		}
		charged.put(key, today);
		String date = Views.date(data.calendar.now());
		JusticeBook.Wanted before = v.justice.of(player.toString());
		boolean citizen = v.players.citizens.containsKey(player.toString());
		Justice.Sentence s = Justice.sentence(o, before == null ? 0 : before.priors, government(v), laws(v), citizen);
		boolean wasOutlaw = v.justice.outlaw(player.toString());
		JusticeBook.Wanted w = v.justice.sentence(player.toString(), name, s, date, today, o.displayName());
		v.justice.addCase(date + "  " + name + ": " + o.displayName().toLowerCase() + " (" + what + "). " + s.text());
		float weight = switch (o) {
			case FELLING -> -1;
			case VANDALISM, BRAWL -> -3;
			case THEFT -> -5;
			default -> 0; // attacks and killings are remembered by their own hooks
		};
		if (weight != 0) {
			PlayerLife.everyday(data, v, player, name, o.displayName(), weight, weight * 2);
		}
		ServerPlayerEntity p = server.getPlayerManager().getPlayer(player);
		if (p != null) {
			p.sendMessage(Text.literal(v.name + ": ").formatted(Formatting.GOLD)
					.append(Text.literal(o.displayName() + ". " + s.text()).formatted(s.warning() ? Formatting.YELLOW : Formatting.RED)), false);
		}
		if (w.outlaw && !wasOutlaw) {
			outlawed(server, data, v, player, w, date);
		}
		data.markDirty();
		return s;
	}

	static void outlawed(MinecraftServer server, WorldData data, Village v, UUID player, JusticeBook.Wanted w, String date) {
		v.addChronicle(date + "  " + w.name + " was declared an outlaw.");
		PlayerLife.deed(data, v, player, w.name, "Was declared an outlaw", -10);
		if (v.players.citizens.containsKey(player.toString())) {
			CivicLife.leave(data, player, "was stripped of citizenship as an outlaw");
		}
		ServerPlayerEntity p = server.getPlayerManager().getPlayer(player);
		if (p != null) {
			p.sendMessage(Text.literal("You're an outlaw in " + v.name + ". Its golems will hunt you and nobody there will deal with you until you pay "
					+ w.owed + " emeralds (/villagers justice pay, in the village).").formatted(Formatting.DARK_RED), false);
		}
	}

	public static boolean outlaw(Village v, UUID player) {
		return on() && v != null && v.justice.outlaw(player.toString());
	}

	/** Pays what the player can towards what they owe {@code v}. Returns what's said. */
	public static String pay(WorldData data, Village v, PlayerEntity player) {
		JusticeBook.Wanted w = v.justice.of(player.getUuidAsString());
		if (w == null || w.owed <= 0) {
			return "You owe " + v.name + " nothing.";
		}
		int have = player.getInventory().count(Items.EMERALD);
		int paid = v.justice.pay(player.getUuidAsString(), have);
		if (paid <= 0) {
			return "You owe " + v.name + " " + w.owed + " emeralds, and have none to pay with.";
		}
		take(player, paid);
		if (v.economy != null) {
			v.economy.treasury += paid;
		}
		String date = Views.date(data.calendar.now());
		data.markDirty();
		if (w.owed <= 0) {
			v.justice.addCase(date + "  " + w.name + " paid what they owed.");
			PlayerLife.deed(data, v, player.getUuid(), player.getName().getString(), "Paid what was owed", 3);
			return "You paid " + paid + " emeralds. You owe " + v.name + " nothing now" + (w.record.stream().anyMatch(r -> r.contains("outlawed")) || w.priors > 0
					? ", and are free to come and go." : ".");
		}
		return "You paid " + paid + " emeralds; " + w.owed + " still owed to " + v.name + (w.outlaw ? " (still an outlaw until it's all paid)." : ".");
	}

	static void take(PlayerEntity player, int emeralds) {
		int left = emeralds;
		var inv = player.getInventory();
		for (int i = 0; i < inv.size() && left > 0; i++) {
			ItemStack s = inv.getStack(i);
			if (s.isOf(Items.EMERALD)) {
				int t = Math.min(left, s.getCount());
				s.decrement(t);
				left -= t;
			}
		}
	}

	/** Whether one of {@code v}'s people is near enough to {@code pos} to see. */
	public static boolean witnessed(ServerWorld world, Village v, BlockPos pos) {
		Box box = new Box(pos).expand(WITNESS_RANGE);
		for (VillagerEntity e : world.getEntitiesByClass(VillagerEntity.class, box, VillagerEntity::isAlive)) {
			VillagerProfile p = WorldData.get(world.getServer()).profileByEntity(e.getUuid());
			if (p != null && p.villageId == v.id && !e.isSleeping()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A player is about to break a block: felling under a forest law, emptying a container, or damaging
	 * the village's buildings, beds, bells or workplaces, if someone sees.
	 */
	public static void blockBroken(ServerWorld world, PlayerEntity player, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
		if (!on() || player.isCreative() || player.isSpectator()) {
			return;
		}
		WorldData data = WorldData.get(world.getServer());
		Village v = PlayerLife.villageAt(data, world.getRegistryKey().getValue().toString(), pos);
		if (v == null) {
			return;
		}
		boolean generated = v.origin == VillageOrigin.VANILLA || v.origin == VillageOrigin.MODDED;
		boolean civic = false;
		for (Building b : v.buildings) {
			if (b.contains(pos.getX(), pos.getY(), pos.getZ())) {
				civic = true;
				break;
			}
		}
		Justice.Offence o = null;
		String what = null;
		if (be instanceof Inventory inv && !inv.isEmpty() && (generated || civic)) {
			o = Justice.Offence.THEFT;
			what = "took what was in a " + state.getBlock().getName().getString().toLowerCase();
		} else if (civic || generated && (state.isIn(BlockTags.BEDS) || state.isOf(net.minecraft.block.Blocks.BELL)
				|| world.getPointOfInterestStorage().getType(pos).isPresent())) {
			o = Justice.Offence.VANDALISM;
			what = "broke a " + state.getBlock().getName().getString().toLowerCase();
		} else if (state.isIn(BlockTags.LOGS) && laws(v).has(Laws.Effect.FOREST)) {
			o = Justice.Offence.FELLING;
			what = "felled a tree";
		}
		if (o == null || !witnessed(world, v, pos)) {
			return;
		}
		offence(world.getServer(), data, v, player.getUuid(), player.getName().getString(), o, what);
	}

	/** Every few seconds: golems go for outlaws in their village. */
	public static void guard(MinecraftServer server, WorldData data, ServerPlayerEntity player, Village here) {
		if (!outlaw(here, player.getUuid()) || player.isCreative() || player.isSpectator()) {
			return;
		}
		ServerWorld world = player.getServerWorld();
		for (IronGolemEntity g : world.getEntitiesByClass(IronGolemEntity.class, player.getBoundingBox().expand(32), IronGolemEntity::isAlive)) {
			if (!g.isPlayerCreated() && g.getTarget() != player) {
				g.setTarget(player);
				g.setAngryAt(player.getUuid());
			}
		}
	}

	// ------------------------------------------------------------------ the village's own people

	/** Each day: fines fall due, and the village's own people may steal or brawl. */
	public static void daily(MinecraftServer server, WorldData data, Village v, List<VillagerProfile> members, Random random) {
		if (!on()) {
			return;
		}
		long today = VillageLife.dayIndex(data.calendar.now());
		String date = Views.date(data.calendar.now());
		if (data.calendar.now().day() == 1 && !v.justice.convictions.isEmpty()) {
			// a season of keeping out of trouble, and one old conviction is forgiven
			v.justice.convictions.replaceAll((k, n) -> n - 1);
			v.justice.convictions.values().removeIf(n -> n <= 0);
			data.markDirty();
		}
		for (String id : v.justice.overdue(today)) {
			JusticeBook.Wanted w = v.justice.of(id);
			v.justice.addCase(date + "  " + w.name + " didn't pay and was declared an outlaw.");
			outlawed(server, data, v, UUID.fromString(id), w, date);
			data.markDirty();
		}
		if (v.society == null || members.isEmpty()) {
			return;
		}
		List<VillagerProfile> adults = SocietyUpkeep.adults(data, v, data.calendar.now());
		double watch = watch(v, adults.size());
		boolean hungry = v.economy != null && v.economy.foodDays() < 5;
		for (VillagerProfile p : adults) {
			if (!p.hasMind()) {
				continue;
			}
			boolean greedy = p.traits.contains(Trait.GREEDY);
			boolean schemer = p.traits.contains(Trait.SCHEMER);
			float temper = p.personality.get(Axis.TEMPER);
			double chance = Justice.villagerChance(p.mood.typicalScore(), hungry, greedy, schemer, p.traits.contains(Trait.HONEST), temper, watch);
			if (random.nextDouble() >= chance) {
				continue;
			}
			Justice.Offence o = Justice.villagerOffence(hungry, greedy, schemer, temper, random);
			if (o == Justice.Offence.THEFT) {
				theft(server, data, v, p, watch, date, random);
			} else {
				brawl(server, data, v, p, adults, watch, date, random);
			}
			data.markDirty();
			return; // one case a day is plenty
		}
	}

	public static double watch(Village v, int people) {
		Governance g = v.society == null ? new Governance() : v.society.governance;
		int militia = 0;
		if (v.society != null) {
			for (Organization o : v.society.organizations) {
				if (o.active() && o.kind == Organization.Kind.MILITIA) {
					militia += o.members.size();
				}
			}
		}
		return Justice.watch(g.policy(Governance.Policy.DEFENCE), militia, people, v.building(BuildingKind.WATCHTOWER) != null, laws(v));
	}

	static void theft(MinecraftServer server, WorldData data, Village v, VillagerProfile thief, double watch, String date, Random random) {
		String what;
		Runnable giveBack;
		if (v.economy != null && v.economy.treasury >= 1) {
			int n = 1 + random.nextInt(3);
			double took = Math.min(n, v.economy.treasury);
			v.economy.treasury -= took;
			what = Math.round(took) + " emerald" + (took == 1 ? "" : "s") + " from the treasury";
			giveBack = () -> v.economy.treasury += took;
		} else if (v.economy != null && v.economy.food() > 2) {
			Good g = v.economy.stock(Good.GRAIN) > 2 ? Good.GRAIN : Good.PRODUCE;
			double took = v.economy.take(g, 2 + random.nextInt(5));
			what = Math.round(took) + " " + g.displayName().toLowerCase() + " from the stores";
			giveBack = () -> v.economy.add(g, took);
		} else {
			what = "a neighbour's tools";
			giveBack = () -> {
			};
		}
		if (!Justice.caught(watch, random)) {
			v.justice.addCase(date + "  Someone took " + what + ". Nobody was caught.");
			v.addChronicle(date + "  Someone took " + what + "; nobody was caught.");
			if (v.society != null) {
				v.society.governance.legitimacy = Math.max(0, v.society.governance.legitimacy - 1);
			}
			return;
		}
		giveBack.run();
		punish(server, data, v, thief, Justice.Offence.THEFT, "stealing " + what, date);
	}

	static void brawl(MinecraftServer server, WorldData data, Village v, VillagerProfile p, List<VillagerProfile> adults, double watch, String date,
			Random random) {
		List<VillagerProfile> others = new ArrayList<>(adults);
		others.remove(p);
		if (others.isEmpty()) {
			return;
		}
		VillagerProfile other = others.get(random.nextInt(others.size()));
		Relationship a = p.relationships.getOrCreate(other.profileId, other.displayName());
		Relationship b = other.relationships.getOrCreate(p.profileId, p.displayName());
		a.addAffinity(-15);
		b.addAffinity(-15);
		p.needs.add(Need.SECURITY, -5);
		other.needs.add(Need.SECURITY, -10);
		if (!Justice.caught(watch, random)) {
			v.justice.addCase(date + "  " + p.displayName() + " and " + other.displayName() + " came to blows; it was hushed up.");
			return;
		}
		punish(server, data, v, p, Justice.Offence.BRAWL, "starting a fight with " + other.displayName(), date);
	}

	/** One of the village's own is caught: punished in the government's way. */
	static void punish(MinecraftServer server, WorldData data, Village v, VillagerProfile p, Justice.Offence o, String what, String date) {
		String id = p.profileId.toString();
		int priors = v.justice.convictions.getOrDefault(id, 0);
		v.justice.convictions.put(id, priors + 1);
		Justice.Punishment pun = Justice.punish(government(v), priors);
		String line = p.displayName() + " was caught " + what + " and " + pun.text() + ".";
		switch (pun) {
			case RESTITUTION -> p.needs.add(Need.RESPECT, -10);
			case FINE -> {
				p.needs.add(Need.COMFORT, -5);
				if (v.economy != null) {
					v.economy.treasury += 2;
				}
			}
			case PENANCE -> p.needs.add(Need.FULFILMENT, -10);
			case STOCKS -> {
				p.needs.add(Need.RESPECT, -20);
				p.needs.add(Need.SECURITY, -5);
			}
			case EXILE -> {
				ServerWorld world = VillageLife.world(server, v);
				if (world != null) {
					VillagerEntity e = world.getEntity(p.entityUuid) instanceof VillagerEntity ve ? ve : null;
					VillageLife.leave(world, data, v, p, e, date, data.calendar.now(), "exiled for " + o.displayName().toLowerCase());
				} else {
					p.needs.add(Need.RESPECT, -20);
				}
			}
		}
		p.addHistory(date + "  Caught " + what + "; " + pun.text() + ".");
		v.justice.addCase(date + "  " + line);
		v.addChronicle(date + "  " + line);
	}
}
