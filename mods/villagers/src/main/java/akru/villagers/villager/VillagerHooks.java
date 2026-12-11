package akru.villagers.villager;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.villager.ai.PriceLogic;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.skills.JobRank;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.event.HistoryRecorder;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.goals.Request;
import akru.villagers.villager.knowledge.Fact;
import akru.villagers.villager.knowledge.FactKind;
import akru.villagers.villager.knowledge.Gossip;
import akru.villagers.villager.knowledge.Rumours;
import akru.villagers.villager.social.GiftLogic;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.village.TradeOffer;
import org.jetbrains.annotations.Nullable;

/**
 * Called from mixins and Fabric events to let villagers' minds affect vanilla behaviour. Every hook
 * is defensive: if anything is missing (no profile, client side) vanilla behaviour is unchanged.
 */
public final class VillagerHooks {
	private VillagerHooks() {
	}

	@Nullable
	private static VillagerProfile profile(Entity villager) {
		if (villager.getWorld().isClient() || villager.getServer() == null) {
			return null;
		}
		VillagerProfile p = WorldData.get(villager.getServer()).profileByEntity(villager.getUuid());
		return p != null && p.hasMind() ? p : null;
	}

	/** Breeding is only for Young adults and Adults who aren't miserable. */
	public static boolean allowBreeding(VillagerEntity villager) {
		VillagerProfile p = profile(villager);
		if (p == null) {
			return true;
		}
		WorldData data = WorldData.get(villager.getServer());
		return GrowthLogic.canHaveChildren(p.lifeStage(data.calendar.now()).stage(), p.mood);
	}

	/** After vanilla prices are set for a player: apply mood, feelings and greed. */
	public static void adjustPrices(VillagerEntity villager, PlayerEntity player) {
		VillagerProfile p = profile(villager);
		if (p == null) {
			return;
		}
		VillagersConfig config = VillagersConfig.get();
		double factor = 0;
		if (config.moodAffectsPrices) {
			Relationship r = p.relationships.get(player.getUuid());
			float affinity = r == null ? 0f : r.affinity;
			Skill primary = ProfessionSkills.forProfession(p.profession);
			JobRank rank = JobRank.of(primary != null, primary == null ? 0 : p.skills.get(primary));
			factor = PriceLogic.factor(p.mood, affinity, p.traits, rank);
		}
		WorldData worldData = WorldData.get(villager.getServer());
		factor += akru.villagers.player.PlayerLife.tier(worldData, worldData.village(p.villageId), player.getUuid()).priceFactor();
		akru.villagers.village.Village village = config.villageEconomy ? WorldData.get(villager.getServer()).village(p.villageId) : null;
		var economy = village == null ? null : village.economy;
		if (!config.moodAffectsPrices && economy == null && factor == 0) {
			return;
		}
		for (TradeOffer offer : villager.getOffers()) {
			double f = factor;
			if (economy != null) {
				f += supplyFactor(economy, offer);
			}
			f = Math.max(-PriceLogic.MAX_TOTAL_CHANGE, Math.min(PriceLogic.MAX_TOTAL_CHANGE, f));
			int base = offer.getAdjustedFirstBuyItem().getCount();
			int delta = PriceLogic.delta(base, f);
			if (delta != 0) {
				offer.increaseSpecialPrice(delta);
			}
		}
	}

	/** How the village's stores move this offer's price: scarce goods cost more, and the village pays more for what it lacks. */
	static double supplyFactor(akru.villagers.village.economy.Economy economy, TradeOffer offer) {
		var cost = offer.getAdjustedFirstBuyItem();
		var sell = offer.getSellItem();
		if (cost.isOf(net.minecraft.item.Items.EMERALD)) {
			var g = akru.villagers.village.economy.Good.ofItem(net.minecraft.registry.Registries.ITEM.getId(sell.getItem()).toString());
			return g == null ? 0 : PriceLogic.supplyFactor(economy.price(g), true);
		}
		var g = akru.villagers.village.economy.Good.ofItem(net.minecraft.registry.Registries.ITEM.getId(cost.getItem()).toString());
		return g == null ? 0 : PriceLogic.supplyFactor(economy.price(g), false);
	}

	/** Goods traded with a player go into (or out of) the village stores, and emeralds into (or out of) its treasury. */
	static void tradeStores(VillagerEntity villager, VillagerProfile p, TradeOffer offer) {
		if (!VillagersConfig.get().villageEconomy) {
			return;
		}
		akru.villagers.village.Village v = WorldData.get(villager.getServer()).village(p.villageId);
		if (v == null || v.economy == null) {
			return;
		}
		var e = v.economy;
		for (var paid : new net.minecraft.item.ItemStack[]{offer.getAdjustedFirstBuyItem(), offer.getSecondBuyItem()}) {
			if (paid.isEmpty()) {
				continue;
			}
			if (paid.isOf(net.minecraft.item.Items.EMERALD)) {
				e.treasury += paid.getCount();
			} else {
				var g = akru.villagers.village.economy.Good.ofItem(net.minecraft.registry.Registries.ITEM.getId(paid.getItem()).toString());
				if (g != null) {
					e.add(g, paid.getCount());
				}
			}
		}
		var sold = offer.getSellItem();
		if (sold.isOf(net.minecraft.item.Items.EMERALD)) {
			e.treasury = Math.max(0, e.treasury - sold.getCount());
		} else {
			var g = akru.villagers.village.economy.Good.ofItem(net.minecraft.registry.Registries.ITEM.getId(sold.getItem()).toString());
			if (g != null) {
				e.take(g, sold.getCount());
			}
		}
	}

	/** A trade with a player: they get to know each other, it builds skill and respect. */
	public static void onTrade(VillagerEntity villager, @Nullable PlayerEntity player) {
		onTrade(villager, player, null);
	}

	public static void onTrade(VillagerEntity villager, @Nullable PlayerEntity player, @Nullable TradeOffer offer) {
		VillagerProfile p = profile(villager);
		if (p == null || player == null) {
			return;
		}
		if (offer != null) {
			tradeStores(villager, p, offer);
		}
		WorldData data = WorldData.get(villager.getServer());
		p.playerTrades++;
		Relationship r = p.relationships.getOrCreate(player.getUuid(), player.getName().getString());
		r.tags.add(RelationTag.PLAYER);
		r.addFamiliarity(3f);
		r.addAffinity(1.5f);
		r.addTrust(1f);
		p.memories.add(Memories.of(MemoryType.TRADED_WITH, player.getUuid(), player.getName().getString(), data.calendar.now(),
				"Traded with " + player.getName().getString()));
		p.skills.practice(Skill.TRADING, 0.5, 1f);
		akru.villagers.player.PlayerLife.everyday(data, data.village(p.villageId), player.getUuid(), player.getName().getString(), "Traded at the market",
				akru.villagers.player.Reputation.TRADE, akru.villagers.player.Reputation.TRADE_DAILY_CAP);
		p.needs.add(Need.RESPECT, 2f);
		p.needs.add(Need.FULFILMENT, 1f);
		data.markDirty();
	}

	/** Being hurt by someone is remembered; by a player, it also hurts the relationship. */
	public static void onDamaged(VillagerEntity villager, DamageSource source, float amount) {
		VillagerProfile p = profile(villager);
		if (p == null || amount <= 0) {
			return;
		}
		Entity attacker = source.getAttacker();
		if (!(attacker instanceof LivingEntity living) || attacker == villager) {
			return;
		}
		WorldData data = WorldData.get(villager.getServer());
		String name = living.getName().getString();
		p.memories.add(Memories.of(MemoryType.ATTACKED, living.getUuid(), name, data.calendar.now(), "Attacked by " + name));
		p.needs.add(Need.SECURITY, -15f);
		if (attacker instanceof PlayerEntity player) {
			Relationship r = p.relationships.getOrCreate(player.getUuid(), name);
			r.tags.add(RelationTag.PLAYER);
			r.addAffinity(-25f);
			r.addTrust(-20f);
			r.addFamiliarity(5f);
			CalendarInstant now = data.calendar.now();
			akru.villagers.player.PlayerLife.everyday(data, data.village(p.villageId), player.getUuid(), name, "Hurt our people",
					akru.villagers.player.Reputation.ATTACKED_VILLAGER, 2 * akru.villagers.player.Reputation.ATTACKED_VILLAGER);
			if (!player.isCreative()) {
				akru.villagers.village.justice.JusticeLife.offence(villager.getServer(), data, data.village(p.villageId), player.getUuid(), name,
						akru.villagers.village.justice.Justice.Offence.ASSAULT, "attacked " + p.displayName());
			}
			p.knowledge.learn(Rumours.aboutPlayer("attack:" + player.getUuid() + ":" + p.profileId + ":" + now.seasonIndex() + ":" + now.day(),
					name + " attacked " + p.displayName(), player.getUuid(), name, -0.5f, now));
		}
		data.markDirty();
	}

	// ------------------------------------------------------------------ talking, giving, gifts

	/** Sneak + right-click: talk to a villager, hand over what they asked for, or give a gift. Otherwise vanilla. */
	public static ActionResult onInteract(PlayerEntity player, VillagerEntity villager, Hand hand) {
		if (!player.isSneaking() && !villager.getWorld().isClient() && refusesTrade(player, villager, hand == Hand.MAIN_HAND)) {
			return ActionResult.FAIL;
		}
		if (!player.isSneaking() || hand != Hand.MAIN_HAND || !VillagersConfig.get().villagerRequests) {
			return ActionResult.PASS;
		}
		if (villager.getWorld().isClient()) {
			return ActionResult.SUCCESS; // the server decides; don't open the trade screen
		}
		VillagerProfile p = profile(villager);
		if (p == null || villager.isBaby() && p.goals.isEmpty() && player.getStackInHand(hand).isEmpty()) {
			if (p != null) {
				say(player, p, villager.isBaby() ? "*giggles*" : "Hello.");
				return ActionResult.SUCCESS;
			}
			return ActionResult.PASS;
		}
		WorldData data = WorldData.get(villager.getServer());
		ItemStack stack = player.getStackInHand(hand);
		Request r = p.goals.request;
		if (!stack.isEmpty() && r != null && id(stack.getItem()).equals(r.itemId)) {
			if (r.onlyFrom != null && !r.onlyFrom.equals(player.getUuid())) {
				say(player, p, "This isn't something you can help with.");
				return ActionResult.SUCCESS;
			}
			int taken = r.deliver(stack.getCount());
			if (!player.getAbilities().creativeMode) {
				stack.decrement(taken);
			}
			if (r.isComplete()) {
				GoalPursuit.completeRequest(p, r, player, data);
				if (r.rewardEmeralds > 0) {
					ItemStack reward = new ItemStack(Items.EMERALD, r.rewardEmeralds);
					if (!player.getInventory().insertStack(reward)) {
						player.dropItem(reward, false);
					}
				}
				say(player, p, r.onlyFrom != null ? "...Thank you. I accept your apology." : "Thank you so much! This means a lot to me."
						+ (r.rewardEmeralds > 0 ? " Here, take this." : ""));
				effects(villager, true);
			} else {
				say(player, p, "Thank you! Still need " + r.remaining() + " more " + (r.remaining() == 1 ? itemName(r.itemId) : Speech.plural(itemName(r.itemId))) + ".");
			}
			data.markDirty();
			return ActionResult.SUCCESS;
		}
		akru.villagers.village.Village home = data.village(p.villageId);
		if (home != null && stack.isOf(Items.EMERALD) && home.justice.of(player.getUuidAsString()) != null
				&& home.justice.of(player.getUuidAsString()).owed > 0) {
			say(player, p, akru.villagers.village.justice.JusticeLife.pay(data, home, player));
			return ActionResult.SUCCESS;
		}
		if (home != null && !stack.isEmpty()) {
			if (akru.villagers.player.PlayerLife.isLetterFor(stack, home)) {
				say(player, p, akru.villagers.player.PlayerLife.deliverLetter(data, home, player, stack));
				effects(villager, true);
				return ActionResult.SUCCESS;
			}
			if (stack.isOf(Items.WRITTEN_BOOK) && stack.getNbt() != null && stack.getNbt().contains(akru.villagers.player.PlayerLife.LETTER_TAG)) {
				akru.villagers.village.Village to = data.village(stack.getNbt().getCompound(akru.villagers.player.PlayerLife.LETTER_TAG).getInt("to"));
				say(player, p, "That letter isn't for us" + (to == null ? "." : "; it's for " + to.name + "."));
				return ActionResult.SUCCESS;
			}
			String line = akru.villagers.player.PlayerLife.hand(data, home, player, stack);
			if (line != null) {
				say(player, p, line);
				effects(villager, !line.startsWith("We don't"));
				return ActionResult.SUCCESS;
			}
		}
		if (!stack.isEmpty()) {
			return gift(player, villager, p, stack, data);
		}
		talk(player, p, data);
		if (home != null) {
			villageNeeds(player, p, home, data);
		}
		return ActionResult.SUCCESS;
	}

	/** At Hated, nobody in the village will trade with the player. */
	static boolean refusesTrade(PlayerEntity player, VillagerEntity villager, boolean say) {
		VillagerProfile p = profile(villager);
		if (p == null) {
			return false;
		}
		WorldData data = WorldData.get(villager.getServer());
		akru.villagers.village.Village v = data.village(p.villageId);
		boolean outlaw = akru.villagers.village.justice.JusticeLife.outlaw(v, player.getUuid());
		if (!outlaw && akru.villagers.player.PlayerLife.tier(data, v, player.getUuid()).trades()) {
			return false;
		}
		if (say) {
			say(player, p, outlaw ? "You're an outlaw here. Pay what you owe first." : "Nobody in " + v.name + " will trade with you.");
			effects(villager, false);
		}
		return true;
	}

	/** After a chat: a letter to carry, or what the village needs. */
	private static void villageNeeds(PlayerEntity player, VillagerProfile p, akru.villagers.village.Village home, WorldData data) {
		String letter = akru.villagers.player.PlayerLife.takeLetter(data, home, player);
		if (letter != null) {
			say(player, p, letter);
			return;
		}
		if (!akru.villagers.player.PlayerLife.tier(data, home, player.getUuid()).trusted()) {
			return;
		}
		if (akru.villagers.player.CivicLife.on()) {
			String id = player.getUuidAsString();
			var ballot = home.players.ballot;
			if (ballot != null && home.players.citizens.containsKey(id) && !ballot.votes.containsKey(id)) {
				say(player, p, "There's an election on " + ballot.date + ". You'll vote, won't you? (/villagers vote)");
				return;
			}
			var standing = home.players.standing.get(id);
			if (standing != null && !standing.offered && akru.villagers.player.CivicLife.verdict(data, home, player.getUuid()).ok()) {
				standing.offered = true;
				data.markDirty();
				say(player, p, "You've been with us a while now. You could be one of us, you know. (/villagers citizenship apply)");
				return;
			}
		}
		for (akru.villagers.player.Quest q : home.players.quests) {
			if (!q.complete() && q.kind != akru.villagers.player.Quest.Kind.LETTER) {
				say(player, p, switch (q.kind) {
					case HUNT -> "Monsters have been at us. Kill them near the village and we'll pay you.";
					default -> "The village needs " + q.remaining() + " " + q.good.displayName().toLowerCase()
							+ (akru.villagers.player.PlayerLife.examples(q.good).equalsIgnoreCase(q.good.displayName()) ? ""
									: " (" + akru.villagers.player.PlayerLife.examples(q.good) + ")") + ". Bring it to any of us"
							+ (home.building(akru.villagers.village.build.BuildingKind.NOTICE_BOARD) != null ? " or the notice board." : ".");
				});
				return;
			}
		}
	}

	private static ActionResult gift(PlayerEntity player, VillagerEntity villager, VillagerProfile p, ItemStack stack, WorldData data) {
		GiftLogic.Kind kind = giftKind(stack);
		long day = villager.getWorld().getTimeOfDay() / 24000L;
		Relationship r = p.relationships.getOrCreate(player.getUuid(), player.getName().getString());
		r.tags.add(RelationTag.PLAYER);
		int food = stack.getItem().getFoodComponent() != null ? stack.getItem().getFoodComponent().getHunger() : 0;
		float gain = GiftLogic.affinity(kind, food, p.traits, r.lastGiftDay == day);
		if (gain <= 0) {
			say(player, p, "I don't really need " + Speech.withArticle(stack.getName().getString().toLowerCase()) + ".");
			return ActionResult.SUCCESS;
		}
		ItemStack one = stack.copyWithCount(1);
		if (!player.getAbilities().creativeMode) {
			stack.decrement(1);
		}
		if (kind == GiftLogic.Kind.FOOD) {
			villager.getInventory().addStack(one);
		}
		r.addAffinity(gain);
		r.addTrust(gain * 0.4f);
		r.addFamiliarity(2f);
		r.lastGiftDay = day;
		akru.villagers.player.PlayerLife.everyday(data, data.village(p.villageId), player.getUuid(), player.getName().getString(), "Brought gifts",
				akru.villagers.player.Reputation.GIFT, akru.villagers.player.Reputation.GIFT_DAILY_CAP);
		p.memories.add(Memories.of(MemoryType.GIFT_RECEIVED, player.getUuid(), player.getName().getString(), data.calendar.now(),
				"Got a gift from " + player.getName().getString()));
		say(player, p, gain >= 5 ? "For me? How kind of you!" : "Oh, thank you.");
		effects(villager, true);
		data.markDirty();
		return ActionResult.SUCCESS;
	}

	static GiftLogic.Kind giftKind(ItemStack stack) {
		if (stack.isFood()) {
			return GiftLogic.Kind.FOOD;
		}
		if (stack.isIn(ItemTags.FLOWERS)) {
			return GiftLogic.Kind.FLOWER;
		}
		Item i = stack.getItem();
		if (i == Items.EMERALD || i == Items.DIAMOND || i == Items.GOLD_INGOT || i == Items.AMETHYST_SHARD) {
			return GiftLogic.Kind.VALUABLE;
		}
		return GiftLogic.Kind.OTHER;
	}

	/** A few words: how they feel about you, what they need, and a bit of news. */
	private static void talk(PlayerEntity player, VillagerProfile p, WorldData data) {
		Relationship r = p.relationships.get(player.getUuid());
		float affinity = r == null ? 0 : r.affinity;
		String greeting = r != null && r.tags.contains(RelationTag.WRONGED_BY) ? "You... I have nothing to say to you."
				: affinity >= 40 ? "Good to see you, friend!" : affinity <= -40 ? "What do you want?" : "Hello there.";
		say(player, p, greeting + " (" + p.mood.displayName().toLowerCase() + ")");
		Request req = p.goals.request;
		if (req != null && (req.onlyFrom == null || req.onlyFrom.equals(player.getUuid()))) {
			say(player, p, "I need " + Speech.count(req.remaining(), itemName(req.itemId)) + " " + req.reason + "."
					+ (req.rewardEmeralds > 0 ? " I'd pay " + req.rewardEmeralds + " emerald" + (req.rewardEmeralds == 1 ? "" : "s") + "." : ""));
		} else if (p.focusGoal != null) {
			say(player, p, "I'm hoping to " + p.goals.describe(p.focusGoal).toLowerCase() + " some day.");
		}
		if (affinity > -20) {
			Random random = new Random(player.getUuid().getMostSignificantBits() ^ data.calendar.now().day() ^ p.profileId.getLeastSignificantBits());
			List<Fact> rumours = p.knowledge.all().stream().filter(f -> f.kind() == FactKind.RUMOUR || f.kind() == FactKind.PLACE).toList();
			if (!rumours.isEmpty()) {
				Fact f = rumours.get(random.nextInt(rumours.size()));
				say(player, p, (f.kind() == FactKind.PLACE ? "Did you know? " : "Have you heard? ") + Speech.spoken(f.text(), p.displayName()) + ".");
			}
		}
	}

	private static void say(PlayerEntity player, VillagerProfile p, String text) {
		player.sendMessage(Text.literal(p.displayName() + ": ").formatted(Formatting.GOLD).append(Text.literal(text).formatted(Formatting.WHITE)), false);
	}

	private static void effects(VillagerEntity v, boolean happy) {
		if (v.getWorld() instanceof ServerWorld world) {
			world.spawnParticles(happy ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.ANGRY_VILLAGER, v.getX(), v.getY() + v.getHeight() + 0.3, v.getZ(),
					5, 0.3, 0.2, 0.3, 0.02);
			world.playSound(null, v.getBlockPos(), happy ? SoundEvents.ENTITY_VILLAGER_YES : SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 1f, 1f);
		}
	}

	static String id(Item item) {
		return Registries.ITEM.getId(item).toString();
	}

	/** "minecraft:iron_ingot" -> "iron ingot". */
	public static String itemName(String itemId) {
		Identifier id = Identifier.tryParse(itemId);
		if (id != null && Registries.ITEM.containsId(id)) {
			return Registries.ITEM.get(id).getName().getString().toLowerCase();
		}
		return itemId;
	}

	// ------------------------------------------------------------------ justice

	/** A villager was killed: loved ones seek justice, witnesses spread the word. */
	public static void onKilled(VillagerEntity villager, VillagerProfile lost, DamageSource source, WorldData data) {
		Entity attacker = source.getAttacker();
		if (attacker == null || !VillagersConfig.get().seekJustice) {
			return;
		}
		CalendarInstant now = data.calendar.now();
		String target;
		String targetName;
		UUID playerId = null;
		if (attacker instanceof PlayerEntity player) {
			playerId = player.getUuid();
			target = "player:" + playerId;
			targetName = player.getName().getString();
		} else if (attacker instanceof Monster) {
			target = "mob:" + Registries.ENTITY_TYPE.getId(attacker.getType());
			targetName = attacker.getType().getName().getString().toLowerCase() + "s";
		} else {
			return;
		}
		for (VillagerProfile other : data.profiles()) {
			if (other == lost || !other.isAlive() || !other.hasMind()
					|| other.lifeStage(now).stage().ordinal() < akru.villagers.core.calendar.LifeStage.TEENAGER.ordinal()) {
				continue;
			}
			Relationship r = other.relationships.get(lost.profileId);
			if (r == null) {
				continue;
			}
			boolean close = r.isFamily() || (r.isFriend() && r.affinity >= 60 && !other.traits.contains(akru.villagers.villager.personality.Trait.FORGIVING));
			if (!close || !other.goals.seekJustice(new Goals.Justice(target, targetName, lost.displayName(), 0))) {
				continue;
			}
			if (playerId != null) {
				Relationship rp = other.relationships.getOrCreate(playerId, targetName);
				rp.tags.add(RelationTag.PLAYER);
				rp.tags.add(RelationTag.WRONGED_BY);
				rp.addAffinity(-40f);
				rp.addTrust(-30f);
				other.memories.add(Memories.of(MemoryType.WRONGED_BY, playerId, targetName, now, targetName + " killed " + lost.displayName()));
			}
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_SEEKS_JUSTICE, List.of(other.profileId), other.villageId,
					other.displayName() + " swore to seek justice for " + lost.displayName() + " against " + (playerId != null ? "" : "the ") + targetName + ".");
		}
		if (playerId != null) {
			akru.villagers.player.PlayerLife.deed(data, data.village(lost.villageId), playerId, targetName, "Killed " + lost.displayName(),
					akru.villagers.player.Reputation.KILLED_VILLAGER);
			akru.villagers.village.justice.JusticeLife.offence(villager.getServer(), data, data.village(lost.villageId), playerId, targetName,
					akru.villagers.village.justice.Justice.Offence.MURDER, "killed " + lost.displayName());
		}
		if (playerId != null && villager.getWorld() instanceof ServerWorld world) {
			Fact news = Rumours.aboutPlayer("killed:" + lost.profileId, targetName + " killed " + lost.displayName(), playerId, targetName, -1f, now);
			for (VillagerEntity witness : world.getEntitiesByClass(VillagerEntity.class, villager.getBoundingBox().expand(24), e -> e != villager && e.isAlive())) {
				VillagerProfile w = profile(witness);
				if (w != null && w.knowledge.learn(news)) {
					Relationship rp = w.relationships.getOrCreate(playerId, targetName);
					rp.tags.add(RelationTag.PLAYER);
					Gossip.hearAboutPlayer(rp, news, w.traits);
				}
			}
		}
		data.markDirty();
	}

	/** A monster died: villagers seeking justice against its kind count it. */
	public static void onMobDeath(LivingEntity entity, @Nullable DamageSource source) {
		if (!(entity instanceof Monster) || entity.getServer() == null || !(entity.getWorld() instanceof ServerWorld world)) {
			return;
		}
		String type = Registries.ENTITY_TYPE.getId(entity.getType()).toString();
		WorldData data = WorldData.get(entity.getServer());
		if (source != null && source.getAttacker() instanceof PlayerEntity player) {
			akru.villagers.player.PlayerLife.killedMonster(data, player, world.getRegistryKey().getValue().toString(), entity.getBlockPos());
		}
		for (VillagerEntity v : world.getEntitiesByClass(VillagerEntity.class, entity.getBoundingBox().expand(48), Entity::isAlive)) {
			VillagerProfile p = profile(v);
			if (p == null) {
				continue;
			}
			Goals.Justice j = p.goals.justice;
			if (j != null && type.equals(j.mobType()) && p.goals.active().contains(LifeGoal.SEEK_JUSTICE)) {
				p.goals.justice = j.withKill();
				data.markDirty();
			}
		}
	}
}
