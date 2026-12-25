package dev.ssrodri.litematicautils;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;

/** Remembers what the player saw in the containers they opened, until they leave the server. */
public final class ChestMemory {
	private static final int OPEN_TICKS = 40;
	/** The contents arrive a little after the screen, so an empty one is only believed after this. */
	private static final int EMPTY_TICKS = 10;

	private static final Map<GlobalPos, Map<Item, Integer>> CHESTS = new HashMap<>();
	private static @Nullable Object connection;
	private static @Nullable GlobalPos clicked;
	private static @Nullable AbstractContainerScreen<?> screen;
	private static int sinceClick;
	private static int openTicks;

	private ChestMemory() {
	}

	/** The player clicked on a block, which may open it. */
	public static void onClick(Minecraft minecraft, BlockPos pos) {
		if (Configs.CHEST_CONTENTS.getBooleanValue() && minecraft.level.getBlockEntity(pos) instanceof Container) {
			clicked = key(minecraft, pos);
			sinceClick = 0;
		}
	}

	static void tick(Minecraft minecraft) {
		if (minecraft.getConnection() != connection) {
			connection = minecraft.getConnection();
			CHESTS.clear();
			clicked = null;
		}

		if (clicked == null || minecraft.player == null) {
			return;
		}

		if (!(minecraft.gui.screen() instanceof AbstractContainerScreen<?> current) || current.getMenu() == minecraft.player.inventoryMenu) {
			if (screen != null || ++sinceClick > OPEN_TICKS) {
				clicked = null;
				screen = null;
			}

			return;
		}

		if (screen != current) {
			// A second screen without another click is not this chest.
			if (screen != null) {
				clicked = null;
				screen = null;
				return;
			}

			screen = current;
			openTicks = 0;
		}

		Map<Item, Integer> contents = new HashMap<>();

		for (Slot slot : current.getMenu().slots) {
			if (slot.container != minecraft.player.getInventory()) {
				add(contents, slot.getItem());
			}
		}

		if (!contents.isEmpty() || ++openTicks > EMPTY_TICKS) {
			CHESTS.put(clicked, contents);
		}
	}

	private static void add(Map<Item, Integer> contents, ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}

		contents.merge(stack.getItem(), stack.getCount(), Integer::sum);
		ItemContainerContents inside = stack.get(DataComponents.CONTAINER);

		if (inside != null) {
			inside.nonEmptyItemCopyStream().forEach(item -> contents.merge(item.getItem(), item.getCount(), Integer::sum));
		}
	}

	/** What was in the container here, or null if it was never opened. */
	public static @Nullable Map<Item, Integer> contents(Minecraft minecraft, BlockPos pos) {
		return CHESTS.get(key(minecraft, pos));
	}

	/** The nearest container in this dimension that had the item. */
	public static @Nullable BlockPos nearest(Minecraft minecraft, Item item) {
		BlockPos center = minecraft.player.blockPosition();
		BlockPos best = null;

		// A container that is gone from a loaded chunk is forgotten.
		CHESTS.keySet().removeIf(key -> key.dimension() == minecraft.level.dimension()
				&& minecraft.level.getChunkSource().hasChunk(key.pos().getX() >> 4, key.pos().getZ() >> 4)
				&& !(minecraft.level.getBlockEntity(key.pos()) instanceof Container));

		for (Map.Entry<GlobalPos, Map<Item, Integer>> entry : CHESTS.entrySet()) {
			BlockPos pos = entry.getKey().pos();

			if (entry.getKey().dimension() == minecraft.level.dimension() && entry.getValue().containsKey(item)
					&& (best == null || pos.distSqr(center) < best.distSqr(center))) {
				best = pos;
			}
		}

		return best;
	}

	/** Both halves of a double chest share the position of one of them. */
	private static GlobalPos key(Minecraft minecraft, BlockPos pos) {
		BlockState state = minecraft.level.getBlockState(pos);

		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
			pos = other.compareTo(pos) < 0 ? other : pos;
		}

		return GlobalPos.of(minecraft.level.dimension(), pos.immutable());
	}
}
