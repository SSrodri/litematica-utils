package dev.ssrodri.litematicautils;

import fi.dy.masa.malilib.config.HudAlignment;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.GuiContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/** The panel with the progress, the material that is running out and what a chest had. */
public final class InfoPanel implements IRenderer {
	private static final int UPDATE_TICKS = 5;
	private static final int MAX_CHEST_LINES = 6;
	private static final int PADDING = 4;
	private static final int MARGIN = 4;
	/** How long the warning stays after the last block is gone. */
	private static final int EMPTY_HAND_TICKS = 100;
	private static final GizmoStyle CHEST = GizmoStyle.strokeAndFill(Theme.WARNING, 2.0F, Theme.WARNING_FILL);

	private static List<Line> lines = List.of();
	private static @Nullable Item material;
	private static @Nullable BlockPos chest;
	private static int emptyHand;
	private static int age;

	private record Line(Component text, int color, float bar) {
		private Line(Component text, int color) {
			this(text, color, -1);
		}
	}

	/** The text on the panel, for the tests. */
	public static List<String> text() {
		return lines.stream().map(line -> line.text().getString()).toList();
	}

	static void tick(Minecraft minecraft) {
		if (minecraft.player == null || minecraft.level == null) {
			lines = List.of();
			material = null;
			chest = null;
			return;
		}

		trackMaterial(minecraft.player);

		if (age++ % UPDATE_TICKS == 0) {
			update(minecraft, minecraft.player);
		}

		if (chest != null) {
			Gizmos.cuboid(chest, 0.02F, CHEST).setAlwaysOnTop();
		}
	}

	private static void trackMaterial(LocalPlayer player) {
		Item held = player.getMainHandItem().getItem();

		if (held instanceof BlockItem) {
			material = held;
			emptyHand = 0;
		} else if (!player.getMainHandItem().isEmpty() || ++emptyHand > EMPTY_HAND_TICKS) {
			material = null;
		}
	}

	private static void update(Minecraft minecraft, LocalPlayer player) {
		List<Line> updated = new ArrayList<>();
		BuildScan.Result scan = BuildScan.latest();
		chest = null;

		if (scan != null) {
			if (Configs.BUILD_PROGRESS.getBooleanValue()) {
				addProgress(updated, scan);
			}

			if (Configs.LOW_MATERIAL_WARNING.getBooleanValue() && material != null && !player.hasInfiniteMaterials()) {
				addMaterial(updated, scan, minecraft, player, material);
			}

			if (Configs.CHEST_CONTENTS.getBooleanValue() && minecraft.hitResult instanceof BlockHitResult hit
					&& hit.getType() != HitResult.Type.MISS) {
				addChest(updated, scan, ChestMemory.contents(minecraft, hit.getBlockPos()));
			}
		}

		lines = List.copyOf(updated);
	}

	private static void addProgress(List<Line> updated, BuildScan.Result scan) {
		int layer = scan.currentLayer();

		if (layer >= 0 && scan.total()[layer] > 0) {
			float part = (float) scan.done()[layer] / scan.total()[layer];
			updated.add(new Line(text("layer", layer + 1, scan.total().length, percent(part)), Theme.TEXT, part));
		}

		int total = scan.totalBlocks();

		if (total > 0) {
			float part = (float) scan.doneBlocks() / total;
			updated.add(new Line(text(scan.isPartial() ? "total_loaded" : "total", percent(part)), Theme.TEXT, part));
		}
	}

	private static void addMaterial(List<Line> updated, BuildScan.Result scan, Minecraft minecraft, LocalPlayer player, Item item) {
		int carried = count(player.getInventory(), item);
		int missing = scan.missing(item);

		if (carried > Configs.LOW_MATERIAL_AMOUNT.getIntegerValue() || carried >= missing) {
			return;
		}

		updated.add(new Line(text("low_material", carried, item.getDefaultInstance().getHoverName(), missing), Theme.WARNING));

		if (Configs.CHEST_CONTENTS.getBooleanValue()) {
			chest = ChestMemory.nearest(minecraft, item);

			if (chest != null) {
				updated.add(new Line(text("material_in_chest", amount(item, ChestMemory.contents(minecraft, chest).get(item)),
						(int) Math.round(Math.sqrt(chest.distSqr(player.blockPosition())))), Theme.TEXT_SECONDARY));
			}
		}
	}

	private static void addChest(List<Line> updated, BuildScan.Result scan, @Nullable Map<Item, Integer> contents) {
		if (contents == null) {
			return;
		}

		List<Map.Entry<Item, Integer>> useful = contents.entrySet().stream()
				.filter(entry -> scan.missing(entry.getKey()) > 0)
				.sorted(Comparator.comparingInt((Map.Entry<Item, Integer> entry) -> entry.getValue()).reversed())
				.toList();
		updated.add(new Line(text(useful.isEmpty() ? "chest_useless" : "chest"), Theme.TEXT_SECONDARY));

		for (Map.Entry<Item, Integer> entry : useful.subList(0, Math.min(useful.size(), MAX_CHEST_LINES))) {
			updated.add(new Line(text("chest_item", entry.getKey().getDefaultInstance().getHoverName(),
					amount(entry.getKey(), entry.getValue())), Theme.TEXT));
		}
	}

	private static int count(Inventory inventory, Item item) {
		int count = 0;

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot).is(item)) {
				count += inventory.getItem(slot).getCount();
			}
		}

		return count;
	}

	/** Whole stacks and the rest, such as "3 stacks + 5". */
	private static Component amount(Item item, int count) {
		int size = item.getDefaultMaxStackSize();

		if (size == 1 || count < size) {
			return Component.literal(Integer.toString(count));
		}

		String name = count / size == 1 ? "stack" : "stacks";
		return count % size == 0 ? text(name, count / size) : text(name + "_and", count / size, count % size);
	}

	/** Rounded down, so that 100 % means finished. */
	private static String percent(float part) {
		return (int) Math.floor(part * 100) + "%";
	}

	private static Component text(String name, Object... args) {
		return Component.translatable(LitematicaUtilsClient.MOD_ID + ".panel." + name, args);
	}

	@Override
	public void onExtractGuiOverlayPost(GuiContext context, float partialTick, ProfilerFiller profiler) {
		Minecraft minecraft = Minecraft.getInstance();

		if (lines.isEmpty() || minecraft.gui.hud.isHidden() || minecraft.gui.hud.getDebugOverlay().showDebugScreen()) {
			return;
		}

		Font font = minecraft.font;
		int width = 0;
		int height = PADDING * 2 - 2;

		for (Line line : lines) {
			width = Math.max(width, font.width(line.text()) + PADDING * 2);
			height += lineHeight(line);
		}

		HudAlignment position = (HudAlignment) Configs.PANEL_POSITION.getOptionListValue();
		int left = switch (position) {
			case TOP_LEFT, CENTER_LEFT, BOTTOM_LEFT -> MARGIN;
			case TOP_CENTER, CENTER, BOTTOM_CENTER -> (context.guiWidth() - width) / 2;
			case TOP_RIGHT, CENTER_RIGHT, BOTTOM_RIGHT -> context.guiWidth() - width - MARGIN;
		};
		int top = switch (position) {
			case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> MARGIN;
			case CENTER_LEFT, CENTER, CENTER_RIGHT -> (context.guiHeight() - height) / 2;
			case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> context.guiHeight() - height - MARGIN;
		};

		context.fill(left, top, left + width, top + height, Theme.PANEL);
		context.outline(left, top, width, height, Theme.BORDER);
		int y = top + PADDING;

		for (Line line : lines) {
			context.text(font, line.text(), left + PADDING, y, line.color(), false);

			if (line.bar() >= 0) {
				int length = width - PADDING * 2;
				context.fill(left + PADDING, y + 10, left + PADDING + length, y + 11, Theme.BORDER);
				context.fill(left + PADDING, y + 10, left + PADDING + Math.round(length * line.bar()), y + 11, Theme.ACCENT);
			}

			y += lineHeight(line);
		}
	}

	private static int lineHeight(Line line) {
		return line.bar() >= 0 ? 14 : 11;
	}
}
