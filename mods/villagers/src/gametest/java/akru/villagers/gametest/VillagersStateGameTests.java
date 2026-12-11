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

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_state_roundtrip")
	public void exportThenLoadRestoresTheState(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> living = new ArrayList<>();
		Village v = village(ctx, 5, living);
		StateService.generate(ctx.getWorld(), 15, v.id, false, 7L);
		Scenario saved = ScenarioIO.fromJson(ScenarioIO.toJson(ScenarioExporter.export(data, "t", v.id)));

		VillagerProfile p = living.get(0);
		String name = p.givenName;
		int parents = p.parents.size();
		String villageName = v.name;
		p.givenName = "Changed";
		p.parents.clear();
		v.name = "Elsewhere";

		ScenarioApplier.apply(ctx.getWorld(), saved, ctx.getAbsolutePos(BlockPos.ORIGIN), false);
		check(p.givenName.equals(name), "name restored");
		check(p.parents.size() == parents, "parents restored");
		check(v.name.equals(villageName), "village name restored");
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
				    {"key": "cy", "given": "Cy", "family": "Stone", "born": "6Sp3", "parents": ["alva"], "traits": ["brave"],
				     "nickname": "Little Cy", "past": ["6Sp3  Born in Testholm."],
				     "knowledge": [{"kind": "LORE", "key": "lore:test", "text": "Alva built the first house", "date": "8Sp1"}]}
				  ]}]}""".formatted(v.id));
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
		ctx.complete();
	}
}
