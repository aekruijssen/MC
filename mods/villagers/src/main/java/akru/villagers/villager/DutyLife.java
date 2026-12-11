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
				builder && home.roads.busy(), roll, (p.personality.get(Axis.WARMTH) + 1f) / 2f,
				akru.villagers.village.SocietyLife.festivalToday(data, p) != null));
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
			case FESTIVAL -> gathering(world, home, p);
			case NONE -> null;
		};
		if (duty == Duties.Duty.FESTIVAL && target != null && target.isWithinDistance(pos, 3)) {
			celebrate(world, v, home, target);
		}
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

	/**
	 * Where they stand at the festival: round the middle of the square (or the bell), each in their
	 * own place in the ring, so the crowd gathers rather than piling up on one block.
	 */
	@Nullable
	static BlockPos gathering(ServerWorld world, Village v, VillagerProfile p) {
		Building square = v.building(BuildingKind.PLAZA);
		int cx = square != null ? square.x + square.width / 2 : v.center.getX();
		int cz = square != null ? square.z + square.depth / 2 : v.center.getZ();
		long h = p.profileId.getLeastSignificantBits();
		double angle = (Math.floorMod(h, 360)) * Math.PI / 180;
		double r = 3 + Math.floorMod(h >> 9, 3);
		int x = cx + (int) Math.round(Math.cos(angle) * r);
		int z = cz + (int) Math.round(Math.sin(angle) * r);
		if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
			return null;
		}
		return new BlockPos(x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	/** Last firework let off over each village, by world time, so the show is steady rather than a barrage. */
	private static final java.util.Map<Integer, Long> FIREWORKS = new java.util.HashMap<>();

	/** At the festival: dancing (a hop), a tune, and once it's getting dark, fireworks over the square. */
	static void celebrate(ServerWorld world, VillagerEntity v, Village home, BlockPos spot) {
		net.minecraft.util.math.random.Random r = world.random;
		if (r.nextInt(6) == 0 && v.isOnGround()) {
			v.getJumpControl().setActive();
		}
		if (r.nextInt(5) == 0) {
			world.spawnParticles(ParticleTypes.NOTE, v.getX(), v.getY() + v.getHeight() + 0.4, v.getZ(), 1, 0.2, 0.1, 0.2, r.nextDouble());
			world.playSound(null, v.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value(), SoundCategory.NEUTRAL, 0.5f,
					(float) Math.pow(2, (r.nextInt(12) - 12) / 12.0));
		}
		long t = Math.floorMod(world.getTimeOfDay(), 24000L);
		Long last = FIREWORKS.get(home.id);
		if (t >= 11000 && t < Duties.FESTIVAL_END && (last == null || world.getTime() - last > 60) && r.nextInt(3) == 0) {
			FIREWORKS.put(home.id, world.getTime());
			firework(world, spot.getX() + r.nextInt(7) - 3 + 0.5, spot.getY() + 1, spot.getZ() + r.nextInt(7) - 3 + 0.5, r);
		}
	}

	static void firework(ServerWorld world, double x, double y, double z, net.minecraft.util.math.random.Random r) {
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		net.minecraft.nbt.NbtCompound fw = rocket.getOrCreateSubNbt("Fireworks");
		fw.putByte("Flight", (byte) (1 + r.nextInt(2)));
		net.minecraft.nbt.NbtList explosions = new net.minecraft.nbt.NbtList();
		net.minecraft.nbt.NbtCompound e = new net.minecraft.nbt.NbtCompound();
		e.putByte("Type", (byte) r.nextInt(5));
		int[] palette = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0xFFFFFF};
		e.putIntArray("Colors", new int[]{palette[r.nextInt(palette.length)], palette[r.nextInt(palette.length)]});
		e.putIntArray("FadeColors", new int[]{palette[r.nextInt(palette.length)]});
		e.putBoolean("Trail", r.nextBoolean());
		e.putBoolean("Flicker", r.nextBoolean());
		explosions.add(e);
		fw.put("Explosions", explosions);
		world.spawnEntity(new net.minecraft.entity.projectile.FireworkRocketEntity(world, x, y, z, rocket));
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
