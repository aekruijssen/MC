package akru.villagers.gametest;

import akru.villagers.core.WorldData;
import akru.villagers.state.StateService;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Society;
import akru.villagers.villager.VillagerMind;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.social.MemoryType;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** In-game tests for village societies running day to day. Each builds its own village in its own batch. */
public class VillagersSocietyGameTests implements FabricGameTest {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	/** A village of {@code n} grown villagers with minds, made directly so it doesn't merge with others. */
	private static Village village(TestContext ctx, int n, List<VillagerProfile> out) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = "Societyvale " + v.id;
		v.cultureId = akru.villagers.content.CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		v.origin = akru.villagers.village.VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		for (int i = 0; i < n; i++) {
			VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(1 + i % 6, 2, 1 + i / 6));
			VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
			Village old = data.village(p.villageId);
			if (old != null) {
				old.members.remove(p.profileId);
			}
			p.villageId = v.id;
			p.birth = data.calendar.now().minusSeasons(10 + i);
			if (!p.hasMind()) {
				VillagerMind.initialize(p, akru.villagers.content.CultureRegistry.get(v.cultureId), List.of(), new Random(i), 1, data.calendar.now());
			}
			v.members.add(p.profileId);
			out.add(p);
		}
		return v;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_society_found")
	public void newVillagesGetASocietyOfTheirOwn(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 6, people);
		v.society = null;
		SocietyLife.ensureAll(data);
		Society s = v.society;
		check(s != null && "recorded".equals(s.origin), "a society was recorded");
		check(s.events.stream().noneMatch(e -> e.kind == HistoricalEvent.Kind.FOUNDING), "no invented founding");
		check(s.governance.leader != null && people.stream().anyMatch(p -> s.governance.leader.is(p.profileId.toString())), "a leader from the village");
		check(people.stream().allMatch(p -> s.faith(p.faith) != null), "everyone follows the faith");
		check(!s.festivals.isEmpty(), "holidays from the culture");
		check(v.chronicle.stream().anyMatch(l -> l.contains("first written down")), "the chronicle notes it");
		// a recorded society doesn't stop a history being generated
		StateService.generate(ctx.getWorld(), 20, v.id, false, 3L);
		check(v.society != null && "generated".equals(v.society.origin) && !v.past.isEmpty(), "generate replaced it without needing 'replace'");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_society_election")
	public void electionsComeRound(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 5, people);
		SocietyLife.found(data, v);
		Governance g = v.society.governance;
		g.type = GovernmentType.ELECTED_MAYOR;
		g.leaderTitle = "Mayor";
		g.termYears = 2;
		String today = data.calendar.now().toDate(akru.villagers.core.VillagersConfig.get().startingYear).format();
		g.nextElection = today;
		int elections = (int) v.society.events.stream().filter(e -> e.kind == HistoricalEvent.Kind.ELECTION).count();
		SocietyLife.daily(data);
		check(v.society.events.stream().filter(e -> e.kind == HistoricalEvent.Kind.ELECTION).count() == elections + 1, "an election was held");
		check(!g.nextElection.equals(today), "the next one is scheduled: " + g.nextElection);
		check(g.leader != null && data.profile(UUID.fromString(g.leader.id)).isAlive(), "someone leads");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_society_festival")
	public void holidaysAreCelebrated(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 3, people);
		SocietyLife.found(data, v);
		var now = data.calendar.now();
		Festival f = new Festival();
		f.key = "test-fest";
		f.name = "Testing Day";
		f.when = now.season().code() + now.day();
		v.society.festivals.add(f);
		SocietyLife.daily(data);
		check(v.chronicle.stream().anyMatch(l -> l.contains("Testing Day was celebrated")), "the village celebrated");
		VillagerProfile p = people.get(0);
		check(p.memories.all().stream().anyMatch(m -> m.type == MemoryType.CELEBRATED), "and remembers it");
		check(SocietyLife.festivalToday(data, p) == f, "it's on today");
		float before = p.needs.get(Need.BELONGING);
		p.needs.set(Need.BELONGING, 20f);
		SocietyLife.celebrate(p, f, 2f);
		check(p.needs.get(Need.BELONGING) > 20f, "celebrating brings people together (" + before + ")");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_society_groups")
	public void guildsAndTheMilitiaForm(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 6, people);
		SocietyLife.found(data, v);
		for (int i = 0; i < 3; i++) {
			people.get(i).profession = "minecraft:armorer";
		}
		for (VillagerProfile p : people) {
			p.personality.set(Axis.BOLDNESS, 0.8f);
		}
		SocietyLife.daily(data);
		Organization smiths = v.society.organizations.stream().filter(o -> o.kind == Organization.Kind.GUILD && "smithing".equals(o.craft)).findFirst().orElse(null);
		check(smiths != null && smiths.members.size() == 3, "the smiths formed a guild");
		check(v.society.organizations.stream().noneMatch(o -> o.kind == Organization.Kind.MILITIA), "no militia without a reason");

		VillagerProfile victim = people.get(5);
		VillagerTracker.recordDeath(data, victim, victim.displayName() + " was slain by a zombie", victim.lastKnownPos, true);
		check(v.society.lastAttack != null, "the attack is remembered");
		check(v.society.events.stream().anyMatch(e -> e.kind == HistoricalEvent.Kind.RAID && e.deaths == 1), "as a raid");
		SocietyLife.daily(data);
		Organization militia = v.society.organizations.stream().filter(o -> o.kind == Organization.Kind.MILITIA).findFirst().orElse(null);
		check(militia != null && militia.members.size() >= 2, "a militia formed after the attack");
		check(militia.members.stream().noneMatch(r -> r.is(victim.profileId.toString())), "the dead don't stand guard");

		// a smith changes trade: they leave the guild, which breaks up below two
		people.get(0).profession = "minecraft:farmer";
		people.get(1).profession = "minecraft:farmer";
		SocietyLife.daily(data);
		check(!smiths.active(), "the guild broke up when the smiths left the trade");
		ctx.complete();
	}
}
