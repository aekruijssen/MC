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
import net.minecraft.entity.Entity;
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
		if (p == null || !VillagersConfig.get().moodAffectsPrices) {
			return;
		}
		Relationship r = p.relationships.get(player.getUuid());
		float affinity = r == null ? 0f : r.affinity;
		Skill primary = ProfessionSkills.forProfession(p.profession);
		JobRank rank = JobRank.of(primary != null, primary == null ? 0 : p.skills.get(primary));
		double factor = PriceLogic.factor(p.mood, affinity, p.traits, rank);
		for (TradeOffer offer : villager.getOffers()) {
			int base = offer.getAdjustedFirstBuyItem().getCount();
			int delta = PriceLogic.delta(base, factor);
			if (delta != 0) {
				offer.increaseSpecialPrice(delta);
			}
		}
	}

	/** A trade with a player: they get to know each other, it builds skill and respect. */
	public static void onTrade(VillagerEntity villager, @Nullable PlayerEntity player) {
		VillagerProfile p = profile(villager);
		if (p == null || player == null) {
			return;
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
		}
		data.markDirty();
	}
}
