package dev.ssrodri.litematicautils;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** Marks an item in the inventory screen. It only draws: moving the item is left to the player. */
public final class ItemHighlight {
	private static final long SHOW_MILLIS = 3_000;
	/** How long to wait for the inventory to be opened before giving up. */
	private static final long WAIT_MILLIS = 15_000;

	private static @Nullable Item item;
	private static long requested;
	private static long firstSeen;

	private ItemHighlight() {
	}

	/** Says where the player has this item, and marks it if it is not in the hotbar. */
	public static Component locate(Player player, Item wanted) {
		Inventory inventory = player.getInventory();
		int slot = find(inventory, wanted);

		if (slot >= 0 && Inventory.isHotbarSlot(slot)) {
			return message("in_hotbar", slot + 1);
		}

		if (slot < 0) {
			return player.getOffhandItem().is(wanted) ? message("in_offhand") : message("not_carried");
		}

		if (Configs.HIGHLIGHT_MISSING_ITEM.getBooleanValue()) {
			item = wanted;
			requested = Util.getMillis();
			firstSeen = 0;
		}

		return message("in_inventory");
	}

	/** The slot with this item, the selected one and the hotbar first, or -1. */
	public static int find(Inventory inventory, Item wanted) {
		if (inventory.getItem(inventory.getSelectedSlot()).is(wanted)) {
			return inventory.getSelectedSlot();
		}

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (inventory.getItem(slot).is(wanted)) {
				return slot;
			}
		}

		return -1;
	}

	/** The item to mark right now. The three seconds start when a screen first shows it. */
	public static boolean isMarked(Slot slot) {
		if (item == null || !slot.getItem().is(item)) {
			return false;
		}

		long now = Util.getMillis();

		if (firstSeen == 0 && now - requested <= WAIT_MILLIS) {
			firstSeen = now;
		}

		if (firstSeen == 0 || now - firstSeen > SHOW_MILLIS) {
			item = null;
			return false;
		}

		return true;
	}

	public static void draw(GuiGraphicsExtractor graphics, Slot slot) {
		if (isMarked(slot)) {
			graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, Theme.ACCENT_FILL);
			graphics.outline(slot.x - 1, slot.y - 1, 18, 18, Theme.ACCENT_BRIGHT);
		}
	}

	private static Component message(String name, Object... args) {
		return Component.translatable(LitematicaUtilsClient.MOD_ID + ".message." + name, args);
	}
}
