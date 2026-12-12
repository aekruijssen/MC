package akru.villagers.village.build;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

import java.util.List;

/**
 * The blocks a village style builds with, so additions match the houses already there: the house
 * parts, the paving of its square (two blocks laid in a pattern inside an edging), the wood of its
 * trees and hedges, and the flowers it grows.
 */
public record Palette(Block foundation, Block floor, Block wall, Block corner, Block beam, Block stairs, Block slab, Block fence,
		Block door, Block window, Block light, Block wallSign, Block seat, Block table,
		Block paveA, Block paveB, Block paveEdge, Block trunk, Block leaves, Block trapdoor, List<Block> flowers) {

	public static final List<String> STYLES = List.of("plains", "desert", "savanna", "taiga", "snow", "jungle", "swamp");

	public static Palette of(String style) {
		return switch (style) {
			case "desert" -> new Palette(Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE,
					Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_DOOR,
					Blocks.GLASS_PANE, Blocks.TORCH, Blocks.JUNGLE_WALL_SIGN, Blocks.SANDSTONE_STAIRS, Blocks.JUNGLE_FENCE,
					Blocks.CHISELED_SANDSTONE, Blocks.CHISELED_RED_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES,
					Blocks.JUNGLE_TRAPDOOR, List.of(Blocks.DANDELION, Blocks.ORANGE_TULIP, Blocks.RED_TULIP, Blocks.ALLIUM));
			case "savanna" -> new Palette(Blocks.COBBLESTONE, Blocks.ACACIA_PLANKS, Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG,
					Blocks.ACACIA_STAIRS, Blocks.ACACIA_SLAB, Blocks.ACACIA_FENCE, Blocks.ACACIA_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.ACACIA_WALL_SIGN, Blocks.ACACIA_STAIRS, Blocks.ACACIA_FENCE,
					Blocks.ORANGE_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES,
					Blocks.ACACIA_TRAPDOOR, List.of(Blocks.ORANGE_TULIP, Blocks.DANDELION, Blocks.RED_TULIP, Blocks.OXEYE_DAISY));
			case "taiga" -> new Palette(Blocks.COBBLESTONE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
					Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.SPRUCE_WALL_SIGN, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE,
					Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES,
					Blocks.SPRUCE_TRAPDOOR, List.of(Blocks.CORNFLOWER, Blocks.LILY_OF_THE_VALLEY, Blocks.BLUE_ORCHID, Blocks.FERN));
			case "snow" -> new Palette(Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.SNOW_BLOCK, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
					Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.SPRUCE_WALL_SIGN, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE,
					Blocks.STONE_BRICKS, Blocks.POLISHED_DIORITE, Blocks.COBBLESTONE, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES,
					Blocks.SPRUCE_TRAPDOOR, List.of(Blocks.LILY_OF_THE_VALLEY, Blocks.CORNFLOWER, Blocks.WHITE_TULIP, Blocks.AZURE_BLUET));
			case "jungle" -> new Palette(Blocks.MOSSY_COBBLESTONE, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG,
					Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.JUNGLE_WALL_SIGN, Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_FENCE,
					Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES,
					Blocks.JUNGLE_TRAPDOOR, List.of(Blocks.BLUE_ORCHID, Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.FERN));
			case "swamp" -> new Palette(Blocks.MUD_BRICKS, Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_LOG,
					Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_SLAB, Blocks.MANGROVE_FENCE, Blocks.MANGROVE_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.MANGROVE_WALL_SIGN, Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_FENCE,
					Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.MUD_BRICKS, Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES,
					Blocks.MANGROVE_TRAPDOOR, List.of(Blocks.BLUE_ORCHID, Blocks.LILY_OF_THE_VALLEY, Blocks.FERN, Blocks.AZURE_BLUET));
			default -> new Palette(Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG,
					Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.OAK_DOOR, Blocks.GLASS_PANE, Blocks.LANTERN,
					Blocks.OAK_WALL_SIGN, Blocks.OAK_STAIRS, Blocks.OAK_FENCE,
					Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.COBBLESTONE, Blocks.OAK_LOG, Blocks.OAK_LEAVES,
					Blocks.OAK_TRAPDOOR, List.of(Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY));
		};
	}
}
