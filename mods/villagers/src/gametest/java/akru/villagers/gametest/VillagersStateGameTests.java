package akru.villagers.gametest;

import akru.villagers.core.WorldData;
import akru.villagers.state.Scenario;
import akru.villagers.state.ScenarioApplier;
import akru.villagers.state.ScenarioExporter;
import akru.villagers.state.ScenarioIO;
import akru.villagers.state.StateService;
import akru.villagers.village.Village;
import akru.villagers.villager.FamilyTree;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * In-game tests for generated history, export and load. Each runs in its own batch so the village it
 * builds doesn't pick up villagers from other tests running at the same time.
 */
public class VillagersStateGameTests implements FabricGameTest {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	/**
	 * A village of {@code n} new villagers, made directly (not by bell detection) so it doesn't merge
	 * with villages from other tests in the shared test world.
	 */
	private static Village village(TestContext ctx, int n, List<VillagerProfile> out) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = "Testvale " + v.id;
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
			v.members.add(p.profileId);
			out.add(p);
		}
		return v;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_generate")
	public void generatedHistoryGivesFamiliesAndAPast(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> living = new ArrayList<>();
		Village v = village(ctx, 8, living);
		var report = StateService.generate(ctx.getWorld(), 25, v.id, false, 42L);
		check(!v.past.isEmpty(), "the village has a history: " + report.lines());
		check(v.founded != null, "and a founding date");
		check(!v.populationHistory.isEmpty(), "and a population record");

		long withParents = living.stream().filter(p -> !p.parents.isEmpty()).count();
		check(withParents > 0, "the living have parents now: " + report.lines());
		for (VillagerProfile p : living) {
			check(p.isAlive(), "the living stay alive");
			check(!p.past.isEmpty(), p.displayName() + " has a past");
			for (var parent : p.parents) {
				VillagerProfile pp = data.profile(parent);
				check(pp != null, "parents exist");
				check(p.familyName.equals(data.profile(p.parents.get(0)).familyName), "family name from a parent");
				check(pp.relationships.get(p.profileId) == null || pp.relationships.get(p.profileId).tags.contains(RelationTag.CHILD),
						"parents know their children");
			}
		}
		long past = data.profiles().stream().filter(p -> p.generated && p.villageId == v.id).count();
		check(past > 0, "ancestors were recorded");
		check(data.profiles().stream().filter(p -> p.generated && p.villageId == v.id).allMatch(p -> !p.isAlive()), "ancestors aren't walking around");
		VillagerProfile someone = living.stream().filter(p -> !p.parents.isEmpty()).findFirst().orElseThrow();
		check(!FamilyTree.ancestors(someone, data::profile, 4).isEmpty(), "a family tree");

		// again without 'replace': refused. With it: the old invented past is replaced, not added to
		StateService.generate(ctx.getWorld(), 25, v.id, false, 43L);
		check(data.profiles().stream().filter(p -> p.generated && p.villageId == v.id).count() == past, "unchanged without replace");
		StateService.generate(ctx.getWorld(), 10, v.id, true, 44L);
		long after = data.profiles().stream().filter(p -> p.generated && p.villageId == v.id).count();
		check(after > 0 && data.profiles().stream().filter(p -> p.generated && p.villageId == v.id)
				.allMatch(p -> p.parents.stream().allMatch(id -> data.profile(id) != null)), "no dangling family links after replace");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_society")
	public void generatedVillagesHaveASociety(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> living = new ArrayList<>();
		Village v = village(ctx, 10, living);
		StateService.generate(ctx.getWorld(), 40, v.id, false, 21L);
		Society s = v.society;
		check(s != null, "the village has a society");
		check(!s.faiths.isEmpty() && !s.festivals.isEmpty() && !s.events.isEmpty() && !s.establishments.isEmpty(), "faith, holidays, events and places");
		for (Ref r : s.refs()) {
			check(r.id != null && data.profile(UUID.fromString(r.id)) != null, "every person in the society exists: " + r.name);
		}
		if (s.governance.leader != null) {
			VillagerProfile leader = data.profile(UUID.fromString(s.governance.leader.id));
			check(leader.isAlive() && v.members.contains(leader.profileId), "the leader lives here");
		}
		for (VillagerProfile p : living) {
			check(s.faith(p.faith) != null, p.displayName() + " follows a faith of the village");
		}
		// it survives saving
		Village copy = Village.fromNbt(v.toNbt());
		check(copy.society != null && copy.society.toJson().equals(s.toJson()), "saved and loaded with the world");
		// and the screens show it
		var view = akru.villagers.net.Views.village(ctx.getWorld().getServer(), v).build();
		List<String> tabs = new ArrayList<>();
		view.getList("tabs", 10).forEach(t -> tabs.add(((net.minecraft.nbt.NbtCompound) t).getString("name")));
		for (String tab : List.of("Governance", "Politics", "Guilds & Groups", "Culture", "Faith", "Holidays", "Establishments", "Chronicle")) {
			check(tabs.contains(tab), "village screen has " + tab + ": " + tabs);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_succession")
	public void aLeadersDeathPassesTheOffice(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> living = new ArrayList<>();
		Village v = village(ctx, 10, living);
		// grown-ups only, so there is always someone to take over
		for (VillagerProfile p : living) {
			p.birth = data.calendar.now().minusSeasons(12 + living.indexOf(p));
		}
		StateService.generate(ctx.getWorld(), 30, v.id, false, 5L);
		Governance g = v.society.governance;
		check(g.leader != null, "there is a leader");
		VillagerProfile old = data.profile(UUID.fromString(g.leader.id));
		int terms = g.terms.size();
		VillagerTracker.recordDeath(data, old, old.displayName() + " fell from a roof", old.lastKnownPos);
		check(g.leader != null && !g.leader.is(old.profileId.toString()), "someone else leads now");
		check(data.profile(UUID.fromString(g.leader.id)).isAlive(), "the new leader is alive");
		check(g.terms.size() == terms + 1 && "died".equals(g.terms.get(terms - 1).ended), "the old term ended with the death");
		check(v.chronicle.stream().anyMatch(l -> l.contains("became " + g.title())), "the chronicle records the succession: " + v.chronicle);
		check(v.society.rolesOf(old.profileId.toString()).stream().noneMatch(r -> r.startsWith(g.title() + " (")), "the dead hold no office");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_roundtrip")
	public void exportThenLoadRestoresTheState(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> living = new ArrayList<>();
		Village v = village(ctx, 5, living);
		StateService.generate(ctx.getWorld(), 15, v.id, false, 7L);
		v.economy = akru.villagers.village.economy.Economy.starting(5, 0.6);
		v.economy.treasury = 42;
		v.heraldry = akru.villagers.village.VillageLife.arms(v, 9L);
		String arms = v.heraldry.blazon;
		Scenario saved = ScenarioIO.fromJson(ScenarioIO.toJson(ScenarioExporter.export(data, "t", v.id)));

		String society = v.society.toJson();
		VillagerProfile p = living.get(0);
		String faith = p.faith;
		String name = p.givenName;
		int parents = p.parents.size();
		String villageName = v.name;
		p.givenName = "Changed";
		p.parents.clear();
		v.name = "Elsewhere";
		v.society = null;
		p.faith = null;
		v.economy = null;
		v.heraldry = null;

		ScenarioApplier.apply(ctx.getWorld(), saved, ctx.getAbsolutePos(BlockPos.ORIGIN), false);
		check(p.givenName.equals(name), "name restored");
		check(p.parents.size() == parents, "parents restored");
		check(v.name.equals(villageName), "village name restored");
		check(v.society != null && v.society.toJson().equals(society), "society restored exactly");
		check(java.util.Objects.equals(p.faith, faith), "faith restored");
		check(v.economy != null && Math.abs(v.economy.treasury - 42) < 1e-6 && v.economy.food() > 0, "stores restored");
		check(v.heraldry != null && v.heraldry.blazon.equals(arms), "arms restored");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_handwritten")
	public void handWrittenStatesBindToRealVillagers(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> living = new ArrayList<>();
		Village v = village(ctx, 1, living);
		Scenario s = ScenarioIO.fromJson("""
				{"villages": [{"bindVillage": %d, "name": "Testholm", "founded": "1Sp1",
				  "past": ["1Sp1  Testholm was founded by Alva Stone."],
				  "people": [
				    {"key": "alva", "given": "Alva", "family": "Stone", "born": "1Sp1", "status": "dead", "died": "7Sp1",
				     "deathCause": "Alva Stone passed away peacefully of old age", "profession": "minecraft:mason"},
				    {"key": "bo", "given": "Bo", "family": "Stone", "born": "5Su2", "status": "moved_away", "died": "8Fa1", "parents": ["alva"]},
				    {"key": "cy", "given": "Cy", "family": "Stone", "born": "6Sp3", "parents": ["alva"], "traits": ["brave"], "faith": "stone",
				     "nickname": "Little Cy", "past": ["6Sp3  Born in Testholm."],
				     "knowledge": [{"kind": "LORE", "key": "lore:test", "text": "Alva built the first house", "date": "8Sp1"}]}
				  ],
				  "society": {
				    "faiths": [{"key": "stone", "name": "The Standing Stone", "focus": "ancestors", "tenets": ["Build to last."], "head": {"id": "cy", "name": "Cy"}}],
				    "governance": {"type": "Hereditary Chief", "leaderTitle": "Stonewarden", "leader": {"id": "cy", "name": "Cy"},
				                   "terms": [{"person": {"id": "alva", "name": "Alva"}, "title": "Stonewarden", "from": "1Sp1", "to": "7Sp1", "ended": "died"},
				                             {"person": {"id": "cy", "name": "Cy"}, "title": "Stonewarden", "from": "7Sp2"}]},
				    "festivals": [{"name": "Stone Day", "kind": "founding", "when": "Sp1"}],
				    "events": [{"date": "1Sp1", "kind": "founding", "title": "Alva Stone founded Testholm."}]
				  }}]}""".formatted(v.id));
		ScenarioApplier.Result r = ScenarioApplier.apply(ctx.getWorld(), s, ctx.getAbsolutePos(BlockPos.ORIGIN), false);
		VillagerProfile cy = living.get(0);
		check(r.bound() == 1 && r.created() == 2, "bound 1, created 2: " + r);
		check(cy.givenName.equals("Cy") && "Little Cy".equals(cy.nickname), "the real villager became Cy");
		check(v.name.equals("Testholm") && v.founded != null && !v.past.isEmpty(), "the village took the file's name and history");
		VillagerProfile alva = data.profile(cy.parents.get(0));
		check(alva != null && alva.status == ProfileStatus.DEAD && alva.generated, "Alva is remembered");
		check(cy.relationships.get(alva.profileId).tags.contains(RelationTag.PARENT), "Cy knows Alva was their parent");
		check(FamilyTree.siblings(cy, FamilyTree.childrenIndex(data.profiles())).size() == 1, "and Bo is their sibling");
		check(data.profiles().stream().anyMatch(p -> p.givenName.equals("Bo") && p.status == ProfileStatus.MOVED_AWAY), "Bo moved away");
		check(cy.knowledge.knows("lore:test"), "lore loaded");
		check(cy.traits.contains(akru.villagers.villager.personality.Trait.BRAVE), "traits loaded");
		Society society = v.society;
		check(society != null, "the society loaded");
		check(society.governance.type == GovernmentType.HEREDITARY_CHIEF && "Stonewarden".equals(society.governance.title()), "its government");
		check(society.governance.leader.is(cy.profileId.toString()), "Cy leads (keys became profile ids)");
		check(society.governance.terms.get(0).person.is(alva.profileId.toString()), "Alva led before");
		check("stone".equals(cy.faith) && society.faith("stone").head.is(cy.profileId.toString()), "Cy keeps the faith");
		check(society.rolesOf(cy.profileId.toString()).stream().anyMatch(x -> x.startsWith("Stonewarden")), "Cy's roles");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_lived_in")
	public void aVillageFoundInNewLandIsGivenItsPastOnce(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new java.util.ArrayList<>();
		Village v = village(ctx, 4, people);
		check(!akru.villagers.state.LivedIn.due(v, 0, akru.villagers.state.LivedIn.SETTLE_TICKS), "not a village players built");
		v.origin = akru.villagers.village.VillageOrigin.VANILLA;
		check(!akru.villagers.state.LivedIn.due(v, 0, 10), "not before its villagers have been seen");
		check(akru.villagers.state.LivedIn.due(v, 0, akru.villagers.state.LivedIn.SETTLE_TICKS), "a generated village, found a while ago");
		var r = StateService.generate(ctx.getWorld(), 20, v.id, false, 7L, true);
		check(!v.past.isEmpty() && v.storied, "given its past: " + r.lines());
		check(r.lines().stream().noneMatch(l -> l.contains("Backed up") || l.contains("last-generated")), "quietly: " + r.lines());
		check(!akru.villagers.state.LivedIn.due(v, 0, akru.villagers.state.LivedIn.SETTLE_TICKS), "and only once");
		ctx.complete();
	}
}
