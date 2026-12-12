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
		boolean teen = stage == LifeStage.TEENAGER;
		boolean elder = stage == LifeStage.ELDER;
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
		// a place of their trade to work in, if they keep none (a teenager learns a parent's trade)
		Building workplace = kept != null || !(adult || teen) ? null : workplace(home, teen ? parentsTrade(data, p) : prof, v.getBlockPos());
		Duties.Duty duty = Duties.duty(new Duties.Inputs(world.getTimeOfDay(), child, adult, kept == null ? null : kept.kind, leader && hall != null,
				guard && adult, wares != null && stall != null && p.soldDay != day, school != null, tavern != null,
				builder && home.roads.busy(), roll, (p.personality.get(Axis.WARMTH) + 1f) / 2f,
				akru.villagers.village.SocietyLife.festivalToday(data, p) != null,
				adult && producer(prof) && home.building(BuildingKind.STOREHOUSE) != null && p.deliveredDay != day,
				adult && home.building(BuildingKind.WELL) != null && p.wateredDay != day
						&& Duties.roll(p.profileId.getMostSignificantBits() ^ 0x5bd1e995L, day) < 0.15,
				adult && akru.villagers.village.FarmLife.farmFor(home, prof, v.getBlockPos()) != null,
				teen, elder, workplace != null, home.building(BuildingKind.PLAZA) != null || home.building(BuildingKind.WELL) != null || !home.bells.isEmpty()));
		p.dutyName = kept != null ? kept.name : (duty == Duties.Duty.WORK || duty == Duties.Duty.APPRENTICE) && workplace != null
				? workplace.kind.displayName().toLowerCase() : null;
		return perform(world, v, p, data, home, duty, kept != null ? keptAt : workplace);
	}

	/** Where villagers on duty are headed, kept to between their updates: vanilla's own wanderings would take them off. */
	private static final java.util.Map<java.util.UUID, Steered> STEERED = new java.util.HashMap<>();
	/** A duty's walk is kept to for this long after it was last set (a little over a scan). */
	static final long STEER_TICKS = 140;

	private record Steered(ServerWorld world, BlockPos to, long until) {
	}

	public static void steer(ServerWorld world, VillagerEntity v, BlockPos to) {
		STEERED.put(v.getUuid(), new Steered(world, to, world.getTime() + STEER_TICKS));
	}

	static void unsteer(VillagerEntity v) {
		STEERED.remove(v.getUuid());
	}

	/** Every few ticks: villagers on duty who've been led off by vanilla's tasks are set back on their way. */
	public static void tick(net.minecraft.server.MinecraftServer server) {
		if (server.getTicks() % 10 != 0 || STEERED.isEmpty()) {
			return;
		}
		for (var it = STEERED.entrySet().iterator(); it.hasNext(); ) {
			var en = it.next();
			Steered s = en.getValue();
			if (s.world().getTime() > s.until() || !(s.world().getEntity(en.getKey()) instanceof VillagerEntity v) || !v.isAlive()) {
				it.remove();
				continue;
			}
			keep(v);
		}
	}

	/** Sets a villager on duty back on their way if something else has taken them off it. Returns true if it did. */
	public static boolean keep(VillagerEntity v) {
		Steered s = STEERED.get(v.getUuid());
		if (s == null || v.isSleeping() || v.hasCustomer() || v.getBrain().hasActivity(net.minecraft.entity.ai.brain.Activity.PANIC)
				|| v.getBrain().hasActivity(net.minecraft.entity.ai.brain.Activity.RAID) || v.getBlockPos().getSquaredDistance(s.to()) <= 4) {
			return false;
		}
		var walk = v.getBrain().getOptionalRegisteredMemory(net.minecraft.entity.ai.brain.MemoryModuleType.WALK_TARGET);
		if (walk.isPresent() && walk.get().getLookTarget().getBlockPos().equals(s.to())) {
			return false;
		}
		v.getBrain().remember(net.minecraft.entity.ai.brain.MemoryModuleType.WALK_TARGET, new net.minecraft.entity.ai.brain.WalkTarget(s.to(), 0.5f, 1));
		return true;
	}

	/** The nearest building of a trade's kinds in the village, or null. */
	@Nullable
	public static Building workplace(Village home, @Nullable String profession, BlockPos near) {
		if (profession == null) {
			return null;
		}
		for (BuildingKind kind : Duties.workplaces(profession)) {
			Building best = null;
			double bestD = Double.MAX_VALUE;
			for (Building b : home.buildings) {
				if (b.kind == kind) {
					int[] c = b.centre();
					double d = near.getSquaredDistance(c[0], c[1], c[2]);
					if (d < bestD) {
						bestD = d;
						best = b;
					}
				}
			}
			if (best != null) {
				return best;
			}
		}
		return null;
	}

	/** A parent's trade, for a teenager to learn: the first living parent with one. */
	@Nullable
	static String parentsTrade(WorldData data, VillagerProfile p) {
		for (java.util.UUID id : p.parents) {
			VillagerProfile parent = data.profile(id);
			if (parent != null && parent.profession != null && !Duties.workplaces(parent.profession).isEmpty()) {
				return parent.profession;
			}
		}
		return p.profession;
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
		if (duty != Duties.Duty.SCHOOL) {
			unseat(v);
		}
		BlockPos target = switch (duty) {
			case SCHOOL -> seat(world, school, p);
			case KEEP -> keptAt != null && keptAt.kind == BuildingKind.SCHOOL ? front(world, keptAt) : inside(keptAt);
			case OFFICE -> inside(hall);
			case TAVERN -> inside(tavern);
			case WATCH -> watch(world, home, p, world.getTimeOfDay());
			case MARKET -> stall == null || wares == null ? null : at(stall.door());
			case BUILD -> RoadLife.next(world, home);
			case FESTIVAL -> gathering(world, home, p);
			case DELIVER -> door(home.building(BuildingKind.STOREHOUSE));
			case FARM -> {
				Building farm = akru.villagers.village.FarmLife.farmFor(home, p.profession, v.getBlockPos());
				yield farm == null ? null : akru.villagers.village.FarmLife.spot(world, farm);
			}
			case WATER -> door(home.building(BuildingKind.WELL));
			case WORK, APPRENTICE -> keptAt == null ? null : keptAt.kind == BuildingKind.PORT || keptAt.kind == BuildingKind.DOCK ? door(keptAt) : inside(keptAt);
			case TEACH -> school == null ? null : front(world, school);
			case PLAY, REST -> gathering(world, home, p);
			case NONE -> null;
		};
		Building storehouse = home.building(BuildingKind.STOREHOUSE);
		long t = Math.floorMod(world.getTimeOfDay(), 24000L);
		boolean cook = duty == Duties.Duty.KEEP && keptAt != null && keptAt.kind == BuildingKind.TAVERN;
		if (cook && storehouse != null && p.fetchedDay != day && t < Duties.DELIVER_START && home.economy != null) {
			// the morning's errand: to the stores for what the kitchen needs
			java.util.Map<String, Integer> list = akru.villagers.village.economy.Kitchen.shopping(home.economy.stock,
					akru.villagers.village.WorkLife.pantry(world, keptAt));
			if (list.isEmpty()) {
				p.fetchedDay = day;
			} else {
				target = door(storehouse);
				if (target != null && target.isWithinDistance(v.getPos(), 3)) {
					p.basket.clear();
					p.basket.putAll(akru.villagers.village.WorkLife.fetch(world, home, list));
					p.fetchedDay = day;
					target = inside(keptAt);
					world.playSound(null, pos, SoundEvents.BLOCK_BARREL_OPEN, SoundCategory.BLOCKS, 0.6f, 1f);
				}
				String first = p.basket.isEmpty() ? list.keySet().iterator().next() : p.basket.keySet().iterator().next();
				hold(v, p, Registries.ITEM.get(new Identifier(first)));
			}
		}
		if (cook && target != null && target.isWithinDistance(v.getPos(), 4)) {
			// in the kitchen: put away what was fetched, keep the bowls and fuel to hand, and cook
			if (!p.basket.isEmpty()) {
				akru.villagers.village.WorkLife.put(akru.villagers.village.WorkLife.containers(world, keptAt), new java.util.LinkedHashMap<>(p.basket));
				p.basket.clear();
				akru.villagers.village.WorkLife.toHand(world, keptAt);
				drop(v, p);
			}
			if (world.random.nextInt(4) == 0) {
				java.util.Map<String, Integer> made = akru.villagers.village.WorkLife.cook(world, keptAt, 1);
				if (!made.isEmpty()) {
					String dish = made.keySet().iterator().next();
					hold(v, p, Registries.ITEM.get(new Identifier(dish)));
				}
			}
		}
		if (duty == Duties.Duty.TAVERN && target != null && target.isWithinDistance(v.getPos(), 4) && p.servedDay != day) {
			p.servedDay = day;
			String dish = akru.villagers.village.WorkLife.serve(world, tavern, new java.util.Random(world.getTime() ^ p.profileId.hashCode()));
			if (dish != null) {
				hold(v, p, Registries.ITEM.get(new Identifier(dish)));
				p.ateFood(dish);
				p.needs.add(akru.villagers.villager.needs.Need.HUNGER, 15);
				p.needs.add(akru.villagers.villager.needs.Need.COMFORT, 6);
				p.needs.add(akru.villagers.villager.needs.Need.BELONGING, 4);
				boolean drink = dish.contains("bottle") || dish.contains("bucket");
				world.playSound(null, pos, drink ? SoundEvents.ENTITY_GENERIC_DRINK : SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.NEUTRAL, 0.7f, 1f);
				ChatterLife.say(world, v, "Mm, " + Speech.withArticle(VillagerHooks.itemName(dish)).replace("a mushroom stew", "mushroom stew")
						.replace("a beetroot soup", "beetroot soup") + "!");
			} else {
				ChatterLife.say(world, v, "Nothing to eat? Some tavern this is.");
			}
		}
		if (duty == Duties.Duty.FESTIVAL && target != null && target.isWithinDistance(pos, 3)) {
			celebrate(world, v, home, target);
		}
		// what they carry
		if (duty == Duties.Duty.FARM && target != null) {
			Building farm = akru.villagers.village.FarmLife.farmFor(home, p.profession, v.getBlockPos());
			if (farm != null && target.isWithinDistance(v.getPos(), 2.5)) {
				Item tool = akru.villagers.village.FarmLife.work(world, v, farm);
				if (tool != null) {
					hold(v, p, tool);
				}
				target = akru.villagers.village.FarmLife.spot(world, farm);
				if (target.isWithinDistance(v.getPos(), 2.5)) {
					return null; // stay and work here
				}
			}
		} else if (duty == Duties.Duty.DELIVER) {
			// the stores first, then anything a particular place needs (honey and milk to the tavern, cane to the library)
			java.util.Map<String, Integer> load = load(v, p);
			java.util.Map<BuildingKind, java.util.Map<String, Integer>> rounds = rounds(home, load);
			if (rounds.isEmpty()) {
				p.deliveredDay = day;
				drop(v, p);
				target = null;
			} else {
				java.util.Map.Entry<BuildingKind, java.util.Map<String, Integer>> next = rounds.entrySet().iterator().next();
				Building to = home.building(next.getKey());
				target = door(to);
				if (target != null && target.isWithinDistance(v.getPos(), 3)) {
					java.util.Map<String, Integer> items = take(v, p, next.getValue());
					if (next.getKey() == BuildingKind.STOREHOUSE) {
						akru.villagers.village.WorkLife.deliver(world, home, items);
					} else {
						akru.villagers.village.WorkLife.put(akru.villagers.village.WorkLife.containers(world, to), items);
						world.playSound(null, pos, SoundEvents.BLOCK_BARREL_CLOSE, SoundCategory.BLOCKS, 0.6f, 1f);
					}
					p.delivered.add(next.getKey());
					rounds.remove(next.getKey());
					if (rounds.isEmpty()) {
						p.deliveredDay = day;
						p.delivered.clear();
						drop(v, p);
						target = null;
					} else {
						target = door(home.building(rounds.keySet().iterator().next()));
					}
				} else {
					hold(v, p, Registries.ITEM.get(new Identifier(next.getValue().keySet().iterator().next())));
				}
			}
		} else if (duty == Duties.Duty.WATER && target != null) {
			if (target.isWithinDistance(v.getPos(), 3)) {
				p.wateredDay = day;
				hold(v, p, Items.WATER_BUCKET);
				world.playSound(null, pos, SoundEvents.ITEM_BUCKET_FILL, SoundCategory.NEUTRAL, 0.8f, 1f);
				world.spawnParticles(ParticleTypes.SPLASH, target.getX() + 0.5, target.getY() + 0.8, target.getZ() + 0.5, 12, 0.3, 0.1, 0.3, 0.1);
				p.needs.add(akru.villagers.villager.needs.Need.COMFORT, 3);
				target = null;
			} else {
				hold(v, p, Items.BUCKET);
			}
		} else if (duty == Duties.Duty.BUILD) {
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
				&& world.getTimeOfDay() % 24000 < Duties.MARKET_END) && !(p.carrying.equals("minecraft:water_bucket") && t < Duties.WATER_END + 1500)
				&& !cook && !(duty == Duties.Duty.TAVERN && p.servedDay == day)) {
			drop(v, p); // (water is carried home, the cook keeps the spoon, and supper is eaten where it's served)
		}
		if (duty == Duties.Duty.SCHOOL && target != null && school != null && world.getBlockState(target).getBlock() instanceof net.minecraft.block.StairsBlock) {
			if (v.getVehicle() != null) {
				return null; // in their seat
			}
			if (target.isWithinDistance(v.getPos(), 1.8)) {
				sit(world, v, target);
				return null;
			}
			return target;
		}
		if (target != null && target.isWithinDistance(pos, 2)) {
			return null; // there already
		}
		return target;
	}

	/** Marks the seats children sit on at school, so any left behind are cleared. */
	public static final String SEAT = "villagers.seat";
	static boolean seating;

	/** The desk a child sits at in school (each their own, as far as the seats go), or the middle of the room. */
	@Nullable
	static BlockPos seat(ServerWorld world, @Nullable Building school, VillagerProfile p) {
		if (school == null) {
			return null;
		}
		java.util.List<BlockPos> seats = new java.util.ArrayList<>();
		int y = school.y + 1;
		for (int x = school.x; x < school.x + school.width; x++) {
			for (int z = school.z; z < school.z + school.depth; z++) {
				BlockPos q = new BlockPos(x, y, z);
				var st = world.getBlockState(q);
				if (st.getBlock() instanceof net.minecraft.block.StairsBlock
						&& st.get(net.minecraft.block.StairsBlock.HALF) == net.minecraft.block.enums.BlockHalf.BOTTOM
						&& world.getBlockState(q.up()).isAir()) {
					seats.add(q);
				}
			}
		}
		if (seats.isEmpty()) {
			return inside(school);
		}
		return seats.get(Math.floorMod(p.profileId.hashCode(), seats.size()));
	}

	/** The front of the class: before the lectern, facing the desks. */
	@Nullable
	static BlockPos front(ServerWorld world, Building school) {
		BlockPos lectern = akru.villagers.village.WorkLife.find(world, school, net.minecraft.block.Blocks.LECTERN);
		if (lectern == null) {
			return inside(school);
		}
		return lectern.offset(world.getBlockState(lectern).get(net.minecraft.block.LecternBlock.FACING));
	}

	/** Sits a child down at their desk. */
	static void sit(ServerWorld world, VillagerEntity v, BlockPos seat) {
		net.minecraft.entity.decoration.ArmorStandEntity stand = net.minecraft.entity.EntityType.ARMOR_STAND.create(world);
		if (stand == null) {
			return;
		}
		net.minecraft.nbt.NbtCompound n = new net.minecraft.nbt.NbtCompound();
		n.putBoolean("Invisible", true);
		n.putBoolean("Marker", true);
		n.putBoolean("NoGravity", true);
		n.putBoolean("Invulnerable", true);
		stand.readCustomDataFromNbt(n);
		stand.setInvisible(true);
		stand.setNoGravity(true);
		stand.addCommandTag(SEAT);
		stand.refreshPositionAndAngles(seat.getX() + 0.5, seat.getY() + 0.05, seat.getZ() + 0.5, v.getYaw(), 0);
		seating = true; // so it isn't taken for an empty seat left behind as it loads
		try {
			world.spawnEntity(stand);
		} finally {
			seating = false;
		}
		v.getBrain().forget(net.minecraft.entity.ai.brain.MemoryModuleType.WALK_TARGET);
		v.startRiding(stand, true);
	}

	/** Gets up from a school seat, if they're in one. */
	public static void unseat(VillagerEntity v) {
		net.minecraft.entity.Entity seat = v.getVehicle();
		if (seat != null && seat.getCommandTags().contains(SEAT)) {
			v.stopRiding();
			seat.discard();
		}
	}

	/** The farmer's, fisher's, butcher's and shepherd's trades make food or goods for the stores. */
	static boolean producer(String profession) {
		String p = profession.contains(":") ? profession.substring(profession.indexOf(':') + 1) : profession;
		return p.equals("farmer") || p.equals("fisherman") || p.equals("butcher") || p.equals("shepherd");
	}

	/**
	 * Where a load goes, in order: the stores, then the tavern (honey, milk, eggs) and the library
	 * (cane), each only if it stands; what a place doesn't stand for goes to the stores.
	 */
	public static java.util.Map<BuildingKind, java.util.Map<String, Integer>> rounds(Village home, java.util.Map<String, Integer> load) {
		java.util.Map<BuildingKind, java.util.Map<String, Integer>> out = new java.util.LinkedHashMap<>();
		boolean stores = home.building(BuildingKind.STOREHOUSE) != null;
		for (java.util.Map.Entry<String, Integer> e : load.entrySet()) {
			BuildingKind to = akru.villagers.village.build.Farms.destination(e.getKey());
			if (to == null || home.building(to) == null) {
				to = stores ? BuildingKind.STOREHOUSE : null;
			}
			if (to != null) {
				out.computeIfAbsent(to, k -> new java.util.LinkedHashMap<>()).merge(e.getKey(), e.getValue(), Integer::sum);
			}
		}
		// the stores first
		java.util.Map<BuildingKind, java.util.Map<String, Integer>> ordered = new java.util.LinkedHashMap<>();
		if (out.containsKey(BuildingKind.STOREHOUSE)) {
			ordered.put(BuildingKind.STOREHOUSE, out.remove(BuildingKind.STOREHOUSE));
		}
		ordered.putAll(out);
		return ordered;
	}

	/** Crops kept back for sowing: a farmer never takes the last of their seed potatoes to the stores. */
	static final java.util.Map<String, Integer> SEED = java.util.Map.of("minecraft:potato", 12, "minecraft:carrot", 12, "minecraft:wheat_seeds", 16,
			"minecraft:beetroot_seeds", 16);

	/**
	 * What they'd take to the stores: a farmer's harvest from their own pockets (less what they keep
	 * for sowing), or for the others a token of the day's work (the economy counts the rest).
	 */
	static java.util.Map<String, Integer> load(VillagerEntity v, VillagerProfile p) {
		java.util.Map<String, Integer> out = new java.util.LinkedHashMap<>();
		String prof = p.profession.contains(":") ? p.profession.substring(p.profession.indexOf(':') + 1) : p.profession;
		// what's in their pockets from the fields and the farm
		var inv = v.getInventory();
		for (int i = 0; i < inv.size(); i++) {
			ItemStack s = inv.getStack(i);
			if (s.isEmpty() || s.hasNbt()) {
				continue;
			}
			String id = Registries.ITEM.getId(s.getItem()).toString();
			if (akru.villagers.village.economy.Good.ofItem(id) != null || akru.villagers.village.build.Farms.destination(id) != null) {
				out.merge(id, s.getCount(), Integer::sum);
			}
		}
		if (prof.equals("farmer")) {
			SEED.forEach((k, keep) -> out.computeIfPresent(k, (key, n) -> n - keep > 0 ? n - keep : null));
		}
		if (out.isEmpty() && p.delivered.isEmpty()) {
			// a token of the day's work, for those whose pockets are empty (the economy counts the rest)
			switch (prof) {
				case "farmer" -> out.put("minecraft:wheat", 6);
				case "fisherman" -> out.put("minecraft:cod", 4);
				case "butcher" -> out.put("minecraft:beef", 3);
				case "shepherd" -> out.put("minecraft:white_wool", 4);
				default -> {
				}
			}
		}
		return out;
	}

	/** Takes what they deliver out of their own pockets, where it came from there; returns the load. */
	static java.util.Map<String, Integer> take(VillagerEntity v, VillagerProfile p, java.util.Map<String, Integer> load) {
		var inv = v.getInventory();
		java.util.Map<String, Integer> left = new java.util.LinkedHashMap<>(load);
		for (int i = 0; i < inv.size(); i++) {
			ItemStack s = inv.getStack(i);
			String id = Registries.ITEM.getId(s.getItem()).toString();
			Integer want = left.get(id);
			if (!s.isEmpty() && want != null && want > 0) {
				int n = Math.min(want, s.getCount());
				s.decrement(n);
				left.put(id, want - n);
			}
		}
		inv.markDirty();
		return load;
	}

	@Nullable
	private static BlockPos door(@Nullable Building b) {
		return b == null ? null : at(b.door());
	}

	/** Off duty: put back whatever we gave them to carry. */
	@Nullable
	public static BlockPos off(VillagerEntity v, VillagerProfile p) {
		p.duty = Duties.Duty.NONE;
		unseat(v);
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
