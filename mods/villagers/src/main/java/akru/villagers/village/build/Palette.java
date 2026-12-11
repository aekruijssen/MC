package akru.villagers.village.build;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

/** The blocks a village style builds with, so additions match the houses already there. */
public record Palette(Block foundation, Block floor, Block wall, Block corner, Block beam, Block stairs, Block slab, Block fence,
		Block door, Block window, Block light, Block wallSign, Block seat, Block table) {

	public static Palette of(String style) {
		return switch (style) {
			case "desert" -> new Palette(Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE,
					Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_DOOR,
					Blocks.GLASS_PANE, Blocks.TORCH, Blocks.JUNGLE_WALL_SIGN, Blocks.SANDSTONE_STAIRS, Blocks.JUNGLE_FENCE);
			case "savanna" -> new Palette(Blocks.COBBLESTONE, Blocks.ACACIA_PLANKS, Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG,
					Blocks.ACACIA_STAIRS, Blocks.ACACIA_SLAB, Blocks.ACACIA_FENCE, Blocks.ACACIA_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.ACACIA_WALL_SIGN, Blocks.ACACIA_STAIRS, Blocks.ACACIA_FENCE);
			case "taiga" -> new Palette(Blocks.COBBLESTONE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
					Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.SPRUCE_WALL_SIGN, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE);
			case "snow" -> new Palette(Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.SNOW_BLOCK, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
					Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.SPRUCE_WALL_SIGN, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE);
			case "jungle" -> new Palette(Blocks.MOSSY_COBBLESTONE, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG,
					Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.JUNGLE_WALL_SIGN, Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_FENCE);
			case "swamp" -> new Palette(Blocks.MUD_BRICKS, Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_LOG,
					Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_SLAB, Blocks.MANGROVE_FENCE, Blocks.MANGROVE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.MANGROVE_WALL_SIGN, Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_FENCE);
			default -> new Palette(Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG,
					Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.OAK_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.OAK_WALL_SIGN, Blocks.OAK_STAIRS, Blocks.OAK_FENCE);
		};
	}
}
