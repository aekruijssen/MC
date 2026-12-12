package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.PopulationLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageOrigin;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Villages that last: settlers and children in the record, given their villagers when the land loads. */
public class VillagersPopulationGameTests implements FabricGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	private static Village emptyVillage(TestContext ctx, String name) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = name + " " + v.id;
		v.cultureId = CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		return v;
	}

	private static void cleanUp(TestContext ctx, WorldData data, Village v) {
		for (var id : List.copyOf(v.members)) {
			VillagerProfile p = data.profile(id);
			Entity e = p == null ? null : ctx.getWorld().getEntity(p.entityUuid);
			if (e != null) {
				e.discard();
			}
		}
		data.removeVillage(v.id);
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_population_settlers")
	public void settlersComeToAnEmptyVillageAndAppearWhenItsLandIsLoaded(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = emptyVillage(ctx, "Emptyfold");
		try {
			CalendarInstant now = data.calendar.now();
			List<VillagerProfile> came = PopulationLife.settle(data, v, List.of(), now, new Random(3));
			check(came.size() >= 2, "a party of settlers: " + came.size());
			check(came.stream().allMatch(p -> p.awaitingBody && v.members.contains(p.profileId)), "in the record, waiting for their villagers");
			check(v.chronicle.stream().anyMatch(l -> l.contains("Settlers came")), "the chronicle tells of it");
			int made = PopulationLife.embody(ctx.getWorld(), data, v, now);
			check(made == came.size(), "each given a villager: " + made + " of " + came.size());
			for (VillagerProfile p : came) {
				check(!p.awaitingBody, p.displayName() + " no longer waiting");
				check(ctx.getWorld().getEntity(p.entityUuid) instanceof VillagerEntity, p.displayName() + "'s villager is in the world");
				check(data.profileByEntity(p.entityUuid) == p, "and it's theirs");
				check(p.villageId == v.id, p.displayName() + " lives in " + v.name);
			}
		} finally {
			cleanUp(ctx, data, v);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_population_births")
	public void aCoupleHasAChildWhoIsBornABaby(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = emptyVillage(ctx, "Cradleby");
		try {
			CalendarInstant now = data.calendar.now();
			List<VillagerProfile> parents = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(2 + i * 2, 2, 2));
				VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
				Village old = data.village(p.villageId);
				if (old != null && old != v) {
					old.members.remove(p.profileId);
				}
				p.villageId = v.id;
				v.members.add(p.profileId);
				p.birth = now.minusSeasons(10);
				parents.add(p);
			}
			PopulationLife.pair(data, v, parents.get(0), parents.get(1), now);
			VillagerProfile child = PopulationLife.child(data, v, parents, now, new Random(5));
			check(child.parents.size() == 2 && child.hasMind(), "a child of both, with a mind of their own");
			check(child.familyName.equals(parents.get(0).familyName), "with the family's name");
			check(child.relationships.get(parents.get(1).profileId) != null, "knowing their parents");
			PopulationLife.embody(ctx.getWorld(), data, v, now);
			check(ctx.getWorld().getEntity(child.entityUuid) instanceof VillagerEntity baby && baby.isBaby(), "born a baby");
		} finally {
			cleanUp(ctx, data, v);
		}
		ctx.complete();
	}

	private static VillagerProfile resident(TestContext ctx, WorldData data, Village v, BlockPos at, CalendarInstant now) {
		VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, at);
		VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
		Village old = data.village(p.villageId);
		if (old != null && old != v) {
			old.members.remove(p.profileId);
		}
		p.villageId = v.id;
		v.members.add(p.profileId);
		p.birth = now.minusSeasons(10);
		return p;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_population_marriage")
	public void aMarriageBetweenVillagesTakesOneToLiveInTheOther(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village big = emptyVillage(ctx, "Wedford");
		Village small = emptyVillage(ctx, "Bridesby");
		try {
			CalendarInstant now = data.calendar.now();
			resident(ctx, data, big, new BlockPos(1, 2, 1), now);
			resident(ctx, data, big, new BlockPos(3, 2, 1), now);
			VillagerProfile bride = resident(ctx, data, small, new BlockPos(5, 2, 5), now);
			var oldBody = bride.entityUuid;
			VillagerProfile mover = akru.villagers.world.WorldLife.marry(ctx.getWorld().getServer(), data, big, small, new Random(2));
			check(mover == bride, "the one from the smaller village moves: " + (mover == null ? "no one" : mover.displayName()));
			check(PopulationLife.partner(data, bride) != null && PopulationLife.partner(data, bride).villageId == big.id, "partnered with someone of " + big.name);
			check(!small.members.contains(bride.profileId) && big.members.contains(bride.profileId) && bride.villageId == big.id, "now of " + big.name);
			check(ctx.getWorld().getEntity(oldBody) == null, "their villager left " + small.name);
			check(bride.awaitingBody, "and waits for one in " + big.name);
			check(big.chronicle.stream().anyMatch(l -> l.contains("married")) && small.chronicle.stream().anyMatch(l -> l.contains("married")), "both villages remember it");
			PopulationLife.embody(ctx.getWorld(), data, big, now);
			check(ctx.getWorld().getEntity(bride.entityUuid) instanceof VillagerEntity, "they arrive in " + big.name);
		} finally {
			cleanUp(ctx, data, big);
			cleanUp(ctx, data, small);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_population_worldgen")
	public void villagesAreCloserTogetherAndBigger(TestContext ctx) {
		var reg = ctx.getWorld().getRegistryManager();
		var set = reg.get(net.minecraft.registry.RegistryKeys.STRUCTURE_SET).get(new net.minecraft.util.Identifier("minecraft", "villages"));
		check(set != null && set.placement() instanceof net.minecraft.world.gen.chunk.placement.RandomSpreadStructurePlacement, "the villages' placement");
		var spread = (net.minecraft.world.gen.chunk.placement.RandomSpreadStructurePlacement) set.placement();
		check(spread.getSpacing() == 20 && spread.getSeparation() == 6, "spacing " + spread.getSpacing() + ", separation " + spread.getSeparation());
		var plains = reg.get(net.minecraft.registry.RegistryKeys.STRUCTURE).get(new net.minecraft.util.Identifier("minecraft", "village_plains"));
		check(plains instanceof net.minecraft.world.gen.structure.JigsawStructure, "plains villages are jigsaws");
		ctx.complete();
	}
}
