package akru.villagers;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;

import akru.villagers.command.VillagersCommand;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarState;
import akru.villagers.core.event.HistoryRecorder;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.core.season.SeasonService;
import akru.villagers.net.Views;
import akru.villagers.net.VillagersNetworking;
import akru.villagers.villager.VillagerHooks;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.skills.ProfessionSkills;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.MinecraftServer;

import java.util.List;

public final class VillagersMain implements ModInitializer {

	@Override
	public void onInitialize() {
		VillagersConfig.load();
		SeasonService.init();
		CultureRegistry.init();
		ProfessionSkills.init();
		akru.villagers.villager.skills.Specialisations.init();
		HistoryRecorder.init();
		VillagersNetworking.init();
		// villages closer together and bigger: a data pack of our own, on unless a player turns it off
		net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(Villagers.MOD_ID).ifPresent(mod ->
				ResourceManagerHelper.registerBuiltinResourcePack(new net.minecraft.util.Identifier(Villagers.MOD_ID, "livelier_villages"), mod,
						net.minecraft.text.Text.literal("Villagers: livelier villages"), net.fabricmc.fabric.api.resource.ResourcePackActivationType.DEFAULT_ENABLED));

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> VillagersCommand.register(dispatcher));

		ServerLifecycleEvents.SERVER_STARTED.register(HistoryRecorder::setServer);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			HistoryRecorder.setServer(null);
			akru.villagers.state.LivedIn.reset();
		});

		ServerEntityEvents.ENTITY_LOAD.register(VillagerTracker::onEntityLoad);
		ServerEntityEvents.ENTITY_LOAD.register(akru.villagers.villager.ChatterLife::onEntityLoad);
		net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
			if (world instanceof net.minecraft.server.world.ServerWorld sw) {
				try {
					akru.villagers.village.justice.JusticeLife.blockBroken(sw, player, pos, state, be);
				} catch (RuntimeException e) {
					Villagers.LOGGER.error("Justice failed on a broken block", e);
				}
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof VillagerEntity villager && entity.getServer() != null) {
				VillagerTracker.onDeath(villager, source, entity.getServer());
			} else {
				akru.villagers.villager.VillagerHooks.onMobDeath(entity, source);
			}
		});
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
				entity instanceof VillagerEntity villager ? akru.villagers.villager.VillagerHooks.onInteract(player, villager, hand)
						: net.minecraft.util.ActionResult.PASS);
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world.isClient() || hand != net.minecraft.util.Hand.MAIN_HAND || !(player instanceof net.minecraft.server.network.ServerPlayerEntity sp)) {
				return net.minecraft.util.ActionResult.PASS;
			}
			return akru.villagers.village.VillageLife.onUseBlock(sp, hit.getBlockPos());
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof VillagerEntity villager) {
				VillagerHooks.onDamaged(villager, source, amount);
			}
			return true; // never blocks damage; we only remember it
		});
		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, keepEquipment) -> {
			if (previous.getServer() != null) {
				VillagerTracker.onConversion(previous, converted, previous.getServer());
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(VillagersMain::tick);
		Villagers.LOGGER.info("Villagers loaded");
	}

	private static void tick(MinecraftServer server) {
		WorldData data = WorldData.get(server);
		SeasonService.tick(server.getOverworld(), data.calendar, calendarListener(server, data));
		VillagerTracker.tick(server);
		akru.villagers.villager.DutyLife.tick(server);
		akru.villagers.world.TrafficLife.tick(server);
		akru.villagers.village.RoadLife.tick(server);
		akru.villagers.villager.ChatterLife.tick(server);
		if (server.getTicks() % 200 == 0) {
			akru.villagers.village.SocietyLife.ensureAll(data);
			akru.villagers.village.VillageDetector.dropDuplicates(server, data);
			akru.villagers.state.LivedIn.tick(server, data);
			akru.villagers.village.VillageLife.ensureAll(server, data);
			akru.villagers.world.WorldLife.ensureAll(server, data);
			akru.villagers.village.RuinLife.tick(server, data);
			akru.villagers.village.PopulationLife.tick(server, data);
		}
	}

	/** Posts season/year change events as the calendar moves. */
	public static CalendarState.DayListener calendarListener(MinecraftServer server, WorldData data) {
		return (before, after) -> {
			data.markDirty();
			akru.villagers.village.SocietyLife.daily(data);
			akru.villagers.village.VillageLife.daily(server, data);
			akru.villagers.world.WorldLife.daily(server, data);
			akru.villagers.player.PlayerLife.daily(server, data);
			if (after.seasonIndex() != before.seasonIndex()) {
				int startingYear = VillagersConfig.get().startingYear;
				if (after.year(startingYear) != before.year(startingYear)) {
					HistoryRecorder.post(data, VillagersEventType.YEAR_CHANGED, List.of(), -1, "Year " + after.year(startingYear) + " began.");
				}
				HistoryRecorder.post(data, VillagersEventType.SEASON_CHANGED, List.of(), -1,
						after.season().displayName() + " began (" + Views.date(after) + ").");
			}
		};
	}
}
