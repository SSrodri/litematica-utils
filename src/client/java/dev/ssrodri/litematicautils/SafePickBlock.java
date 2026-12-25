package dev.ssrodri.litematicautils;

import fi.dy.masa.litematica.interfaces.ISchematicPickBlockEventListener;
import fi.dy.masa.litematica.schematic.pickblock.SchematicPickBlockEventResult;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Limits Litematica's pick block to what the number keys do. For an item outside of the hotbar, Litematica clicks
 * in the inventory while it is closed. Here the item is only marked, and the player moves it.
 */
public final class SafePickBlock implements ISchematicPickBlockEventListener {
	@Override
	public Supplier<String> getName() {
		return () -> LitematicaUtilsClient.MOD_ID;
	}

	@Override
	public SchematicPickBlockEventResult onSchematicPickBlockPrePick(Level schematicWorld, BlockPos pos, BlockState state, ItemStack stack) {
		Minecraft minecraft = Minecraft.getInstance();

		// Creative players may take any item, and the game has its own packet for that.
		if (!Configs.SAFE_PICK_BLOCK.getBooleanValue() || minecraft.player == null || minecraft.player.hasInfiniteMaterials() || stack.isEmpty()) {
			return SchematicPickBlockEventResult.SUCCESS;
		}

		Inventory inventory = minecraft.player.getInventory();
		int slot = ItemHighlight.find(inventory, stack.getItem());

		if (slot >= 0 && Inventory.isHotbarSlot(slot)) {
			inventory.setSelectedSlot(slot);
		} else {
			minecraft.gui.hud.setOverlayMessage(Component.translatable(LitematicaUtilsClient.MOD_ID + ".message.pick",
					stack.getHoverName(), ItemHighlight.locate(minecraft.player, stack.getItem())), false);
		}

		return SchematicPickBlockEventResult.CANCEL;
	}

	@Override
	public SchematicPickBlockEventResult onSchematicPickBlockStart(boolean closest) {
		return SchematicPickBlockEventResult.SUCCESS;
	}

	@Override
	public SchematicPickBlockEventResult onSchematicPickBlockPreGather(Level schematicWorld, BlockPos pos, BlockState state) {
		return SchematicPickBlockEventResult.SUCCESS;
	}

	@Override
	public void onSchematicPickBlockCancelled(Supplier<String> canceller) {
	}

	@Override
	public void onSchematicPickBlockSuccess() {
	}
}
