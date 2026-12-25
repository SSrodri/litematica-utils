package dev.ssrodri.litematicautils;

import dev.ssrodri.litematicautils.mixin.BlockItemInvoker;
import fi.dy.masa.litematica.materials.MaterialCache;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** Works out what a click would place, and whether the schematic wants that. */
public final class PlacementCheck {
	/** The properties a player chooses by aiming. Others, such as fence connections, depend on the neighbors. */
	private static final List<Property<?>> ORIENTATION = List.of(
			BlockStateProperties.FACING,
			BlockStateProperties.FACING_HOPPER,
			BlockStateProperties.HORIZONTAL_FACING,
			BlockStateProperties.VERTICAL_DIRECTION,
			BlockStateProperties.AXIS,
			BlockStateProperties.ORIENTATION,
			BlockStateProperties.ROTATION_16,
			BlockStateProperties.HALF,
			BlockStateProperties.SLAB_TYPE,
			BlockStateProperties.DOOR_HINGE,
			BlockStateProperties.ATTACH_FACE,
			BlockStateProperties.BELL_ATTACHMENT,
			BlockStateProperties.HANGING,
			BlockStateProperties.DOUBLE_BLOCK_HALF,
			BlockStateProperties.BED_PART
	);

/** How many of something are in the block, and the settings a player clicks into it. */
private static final List<Property<?>> AMOUNT = List.of(
		BlockStateProperties.SLAB_TYPE,
		BlockStateProperties.LAYERS,
		BlockStateProperties.CANDLES,
		BlockStateProperties.PICKLES,
		BlockStateProperties.EGGS,
		BlockStateProperties.FLOWER_AMOUNT,
		BlockStateProperties.SEGMENT_AMOUNT,
		BlockStateProperties.DELAY,
		BlockStateProperties.MODE_COMPARATOR
);

private PlacementCheck() {
	}

	/** The reason why this click must not place its block, or null if it may go ahead. */
	public static @Nullable Component problem(Player player, InteractionHand hand, BlockHitResult hit) {
		ItemStack stack = player.getItemInHand(hand);

		// Easy Place aims its own clicks, so what it sends cannot be judged by where the player looks.
		if (!(stack.getItem() instanceof BlockItem item) || fi.dy.masa.litematica.config.Configs.Generic.EASY_PLACE_MODE.getBooleanValue()) {
			return null;
		}

		// Chests, doors and the like open instead, unless the player sneaks.
		if (!player.isSecondaryUseActive() && isInteractive(player.level().getBlockState(hit.getBlockPos()).getBlock())) {
			return null;
		}

		BlockPlaceContext context = item.updatePlacementContext(new BlockPlaceContext(player, hand, stack, hit));

		if (context == null || !context.canPlace()) {
			return null;
		}

		BlockState expected = SchematicMatcher.expectedState(context.getClickedPos());

		if (expected == null) {
			return null;
		}

		if (expected.isAir()) {
			return Configs.PLACE_GUARD_EMPTY.getBooleanValue() ? message("nothing_here") : null;
		}

		BlockState placed = ((BlockItemInvoker) item).litematicaUtils$getPlacementState(context);

		// The game itself refuses this one.
		if (placed == null) {
			return null;
		}

		if (placed.getBlock() != expected.getBlock()) {
			// A torch on the floor where one on the wall is wanted: the right item, placed the wrong way.
			if (expected.getBlock().asItem() == item) {
				return message("wrong_direction", expected.getBlock().getName());
			}

			if (!isFirstStep(stack, expected)) {
				ItemStack needed = MaterialCache.getInstance().getRequiredBuildItemForState(expected);
				return needed.isEmpty() ? message("wrong_block", expected.getBlock().getName())
						: message("wrong_block_where", expected.getBlock().getName(), ItemHighlight.locate(player, needed.getItem()));
			}
		}

		return sameOrientation(placed, expected) ? null : message("wrong_direction", expected.getBlock().getName());
	}

	/** Blocks that are made from another one: farmland and paths from dirt, a potted flower from a pot. */
	private static boolean isFirstStep(ItemStack stack, BlockState expected) {
		if (stack.is(Items.DIRT) && (expected.is(Blocks.GRASS_BLOCK) || expected.is(Blocks.DIRT_PATH))) {
			return true;
		}

		return MaterialCache.getInstance().getItems(expected).stream().anyMatch(needed -> stack.is(needed.getItem()));
	}

/** Whether a block is finished. What changes by itself, such as fence connections or redstone power, is ignored. */
public static boolean isBuilt(BlockState state, BlockState expected) {
	if (state == expected) {
		return true;
	}

	if (state.getBlock() != expected.getBlock() || !sameOrientation(state, expected)) {
		return false;
	}

	for (Property<?> property : AMOUNT) {
		if (expected.hasProperty(property) && !state.getValue(property).equals(expected.getValue(property))) {
			return false;
		}
	}

	return true;
}

private static boolean sameOrientation(BlockState placed, BlockState expected) {
		for (Property<?> property : ORIENTATION) {
			if (!placed.hasProperty(property) || !expected.hasProperty(property)) {
				continue;
			}

			// The first half of a double slab can be either one.
			if (property == BlockStateProperties.SLAB_TYPE && expected.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
				continue;
			}

			if (!placed.getValue(property).equals(expected.getValue(property))) {
				return false;
			}
		}

		return true;
	}

	/** Whether the block reacts to a click, which shows in it replacing one of the two methods for that. */
	private static boolean isInteractive(Block block) {
		return overrides(block, "useWithoutItem", BlockState.class, Level.class, BlockPos.class, Player.class, BlockHitResult.class)
				|| overrides(block, "useItemOn", ItemStack.class, BlockState.class, Level.class, BlockPos.class, Player.class,
						InteractionHand.class, BlockHitResult.class);
	}

	private static boolean overrides(Block block, String method, Class<?>... parameters) {
		for (Class<?> type = block.getClass(); type != null && type != BlockBehaviour.class; type = type.getSuperclass()) {
			try {
				type.getDeclaredMethod(method, parameters);
				return true;
			} catch (NoSuchMethodException e) {
				// Look in the parent class.
			}
		}

		return false;
	}

	private static Component message(String name, Object... args) {
		return Component.translatable(LitematicaUtilsClient.MOD_ID + ".message." + name, args);
	}
}
