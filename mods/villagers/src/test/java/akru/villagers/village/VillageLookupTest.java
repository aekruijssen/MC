package akru.villagers.village;

import akru.villagers.core.WorldData;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Finding which village a position or bell belongs to (no world needed). */
class VillageLookupTest {
	private static Village add(WorldData data, String name, String dim, BlockPos center) {
		Village v = data.newVillage();
		v.name = name;
		v.dimension = dim;
		v.center = center;
		v.bells.add(center);
		return v;
	}

	@Test
	void nearestPicksClosestWithinRadiusInSameDimension() {
		WorldData data = new WorldData();
		Village a = add(data, "A", "minecraft:overworld", new BlockPos(0, 64, 0));
		Village b = add(data, "B", "minecraft:overworld", new BlockPos(100, 64, 0));
		add(data, "N", "minecraft:the_nether", new BlockPos(60, 64, 0));

		assertSame(a, VillageDetector.nearest(data, "minecraft:overworld", new BlockPos(40, 64, 0), 64));
		assertSame(b, VillageDetector.nearest(data, "minecraft:overworld", new BlockPos(60, 64, 0), 64));
		assertNull(VillageDetector.nearest(data, "minecraft:overworld", new BlockPos(0, 64, 300), 64));
	}

	@Test
	void bellsCloseTogetherBelongToTheSameVillage() {
		WorldData data = new WorldData();
		Village a = add(data, "A", "minecraft:overworld", new BlockPos(0, 64, 0));
		assertSame(a, VillageDetector.byBell(data, "minecraft:overworld", new BlockPos(20, 64, 10)));
		assertNull(VillageDetector.byBell(data, "minecraft:overworld", new BlockPos(200, 64, 0)));
		assertNull(VillageDetector.byBell(data, "minecraft:the_nether", new BlockPos(0, 64, 0)));
	}
}
