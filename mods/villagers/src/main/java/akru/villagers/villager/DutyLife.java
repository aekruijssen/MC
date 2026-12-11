package akru.villagers.villager;

import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.RoadLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Places;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Society;
import akru.villagers.villager.personality.Axis;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * Puts {@link Duties} into the world: finds the building a villager's duty takes them to, puts the
 * right thing in their hand (a shovel for the road, their wares for market), and does the work when
 * they get there.
 */
public final class DutyLife {
	/** How near the market stall counts as being at it. */
	static final double AT_STALL = 3.5;

	private DutyLife() {
	}

	/** Where the villager's routine takes them now, or null to let them be. */
	@Nullable
	public static BlockPos target(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data) {
		Village home = data.village(p.villageId);
		if (home == null || !home.dimension.equals(world.getRegistryKey().getValue().toString())) {
			return off(v, p);
		}
		long day = VillageLife.dayIndex(data.calendar.now());
		Society s = home.society;
		String id = p.profileId.toString();
		LifeStage stage = p.lifeStage(data.calendar.now()).stage();
		boolean child = stage == LifeStage.CHILD || stage == LifeStage.TEENAGER;
		boolean adult = stage == LifeStage.YOUNG_ADULT || stage == LifeStage.ADULT;

		Establishment kept = null;
		Building keptAt = null;
		boolean guard = false;
		boolean leader = false;
		if (s != null) {
			for (Establishment e : s.establishments) {
				if (e.open() && e.keeper != null && e.keeper.is(id)) {
					Building b = Places.of(e, home.buildings);
					if (b != null) {
						kept = e;
						keptAt = b;
						break;
					}
				}
			}
			guard = s.organizations.stream().anyMatch(o -> o.active() && o.kind == Organization.Kind.MILITIA && o.members.stream().anyMatch(r -> r.is(id)));
			leader = s.governance.leader != null && s.governance.leader.is(id);
		}
		Building hall = home.building(BuildingKind.TOWN_HALL);
		Building school = home.building(BuildingKind.SCHOOL);
		Building tavern = home.building(BuildingKind.TAVERN);
		Building stall = home.building(BuildingKind.MARKET_STALL);
		String wares = Duties.wares(p.profession);
		double roll = Duties.roll(p.profileId.getLeastSignificantBits(), day);
		String prof = p.profession == null ? "" : p.profession;
		boolean builder = adult && (prof.isEmpty() || prof.endsWith("none") || prof.endsWith("nitwit") || prof.endsWith("mason")
				|| Duties.roll(p.profileId.getMostSignificantBits(), 0) < 0.25);
		Duties.Duty duty = Duties.duty(new Duties.Inputs(world.getTimeOfDay(), child, adult, kept == null ? null : kept.kind, leader && hall != null,
				guard && adult, wares != null && stall != null && p.soldDay != day, school != null, tavern != null,
				builder && home.roads.busy(), roll, (p.personality.get(Axis.WARMTH) + 1f) / 2f));
		p.dutyName = kept != null ? kept.name : null;
		return perform(world, v, p, data, home, duty, keptAt);
	}

	/** Goes about a duty: where to walk, what to carry, and the work done on arrival. Returns where to walk, or null. */
	@Nullable
	public static BlockPos perform(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data, Village home, Duties.Duty duty,
			@Nullable Building keptAt) {
		ChatterLife.onDuty(world, v, p, p.duty, duty, Duties.wares(p.profession));
		p.duty = duty;
		long day = VillageLife.dayIndex(data.calendar.now());
		Building hall = home.building(BuildingKind.TOWN_HALL);
		Building school = home.building(BuildingKind.SCHOOL);
		Building tavern = home.building(BuildingKind.TAVERN);
		Building stall = home.building(BuildingKind.MARKET_STALL);
		String wares = Duties.wares(p.profession);
		BlockPos pos = v.getBlockPos();
		BlockPos target = switch (duty) {
			case SCHOOL -> inside(school);
			case KEEP -> inside(keptAt);
			case OFFICE -> inside(hall);
			case TAVERN -> inside(tavern);
			case WATCH -> watch(world, home, p, world.getTimeOfDay());
			case MARKET -> stall == null || wares == null ? null : at(stall.door());
			case BUILD -> RoadLife.next(world, home);
			case NONE -> null;
		};
		// what they carry
		if (duty == Duties.Duty.BUILD) {
			hold(v, p, Items.IRON_SHOVEL);
			if (target != null && target.isWithinDistance(v.getPos(), RoadLife.REACH + 1)) {
				RoadLife.work(world, v, home, data);
				target = RoadLife.next(world, home);
			}
		} else if (duty == Duties.Duty.WATCH) {
			hold(v, p, Items.IRON_SWORD);
		} else if (duty == Duties.Duty.MARKET && target != null) {
			Item item = Registries.ITEM.get(new Identifier(wares));
			if (target.isWithinDistance(v.getPos(), AT_STALL)) {
				// sold: wares for an emerald
				hold(v, p, Items.EMERALD);
				p.soldDay = day;
				world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY() + v.getHeight() + 0.3, v.getZ(), 5, 0.4, 0.3, 0.4, 0.02);
				world.playSound(null, pos, SoundEvents.ENTITY_VILLAGER_YES, SoundCategory.NEUTRAL, 0.8f, 1f);
				if (home.economy != null) {
					home.economy.treasury += 0.05; // a small market toll
				}
				target = null;
			} else if (item != Items.AIR) {
				hold(v, p, item);
			}
		} else if (p.carrying != null && !(p.carrying.equals("minecraft:emerald") && p.soldDay == day && duty == Duties.Duty.NONE
				&& world.getTimeOfDay() % 24000 < Duties.MARKET_END)) {
			drop(v, p);
		}
		if (target != null && target.isWithinDistance(pos, 2)) {
			return null; // there already
		}
		return target;
	}

	/** Off duty: put back whatever we gave them to carry. */
	@Nullable
	public static BlockPos off(VillagerEntity v, VillagerProfile p) {
		p.duty = Duties.Duty.NONE;
		if (p.carrying != null) {
			drop(v, p);
		}
		return null;
	}

	@Nullable
	private static BlockPos inside(@Nullable Building b) {
		return b == null ? null : at(b.centre());
	}

	private static BlockPos at(int[] c) {
		return new BlockPos(c[0], c[1], c[2]);
	}

	/** The watchtower's foot, or a round of the village's edge, moving on every hour or so. */
	@Nullable
	static BlockPos watch(ServerWorld world, Village v, VillagerProfile p, long time) {
		Building tower = v.building(BuildingKind.WATCHTOWER);
		long round = time / 1200 + (p.profileId.getLeastSignificantBits() & 7);
		if (tower != null && round % 3 == 0) {
			return at(tower.door());
		}
		double angle = (round % 8) * Math.PI / 4;
		int r = 24;
		int x = v.center.getX() + (int) Math.round(Math.cos(angle) * r);
		int z = v.center.getZ() + (int) Math.round(Math.sin(angle) * r);
		if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
			return null;
		}
		return new BlockPos(x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	private static void hold(VillagerEntity v, VillagerProfile p, Item item) {
		if (v.hasCustomer()) {
			return;
		}
		String id = Registries.ITEM.getId(item).toString();
		ItemStack hand = v.getMainHandStack();
		if (hand.isEmpty() || p.carrying != null && Registries.ITEM.getId(hand.getItem()).toString().equals(p.carrying)) {
			v.equipStack(EquipmentSlot.MAINHAND, new ItemStack(item));
			v.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0f);
			p.carrying = id;
		}
	}

	private static void drop(VillagerEntity v, VillagerProfile p) {
		if (v.hasCustomer()) {
			return;
		}
		ItemStack hand = v.getMainHandStack();
		if (!hand.isEmpty() && Registries.ITEM.getId(hand.getItem()).toString().equals(p.carrying)) {
			v.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}
		p.carrying = null;
	}
}
