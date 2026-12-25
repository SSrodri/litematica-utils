package dev.ssrodri.litematicautils;

import dev.ssrodri.litematicautils.SchematicMatcher.Region;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.materials.MaterialCache;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Marks the nearby gaps in the schematic that the block in the hand is for. */
public final class HeldBlockHighlight {
	private static final int UPDATE_TICKS = 4;
	private static final int MAX_BOXES = 256;
	private static final GizmoStyle STYLE = GizmoStyle.strokeAndFill(Theme.ACCENT_BRIGHT, 2.0F, Theme.GAP_FILL);

	private static List<BlockPos> gaps = List.of();
	private static int age;

	private HeldBlockHighlight() {
	}

	public static List<BlockPos> gaps() {
		return gaps;
	}

	static void tick(Minecraft minecraft) {
		if (minecraft.level == null || minecraft.player == null || !Configs.HIGHLIGHT_HELD_BLOCK.getBooleanValue()) {
			gaps = List.of();
			return;
		}

		if (age++ % UPDATE_TICKS == 0) {
			Item item = minecraft.player.getMainHandItem().getItem();
			gaps = item instanceof BlockItem ? find(minecraft, item) : List.of();
		}

		for (BlockPos pos : gaps) {
			Gizmos.cuboid(pos, -0.05F, STYLE).setAlwaysOnTop();
		}
	}

	private static List<BlockPos> find(Minecraft minecraft, Item item) {
		BlockPos center = minecraft.player.blockPosition();
		int range = Configs.HIGHLIGHT_HELD_RANGE.getIntegerValue();
		List<BlockPos> found = new ArrayList<>();

		for (Region region : SchematicMatcher.regions()) {
			BoundingBox box = region.box();
			int minX = Math.max(box.minX(), center.getX() - range);
			int minY = Math.max(box.minY(), center.getY() - range);
			int minZ = Math.max(box.minZ(), center.getZ() - range);
			int maxX = Math.min(box.maxX(), center.getX() + range);
			int maxY = Math.min(box.maxY(), center.getY() + range);
			int maxZ = Math.min(box.maxZ(), center.getZ() + range);

			// Out of range. betweenClosed must not get such a box: it would practically never end.
			if (minX > maxX || minY > maxY || minZ > maxZ) {
				continue;
			}

			for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
				if (!DataManager.getRenderLayerRange().isPositionWithinRange(pos)) {
					continue;
				}

				BlockState expected = SchematicMatcher.stateIn(region, pos);

				if (expected == null || expected.isAir()
						|| MaterialCache.getInstance().getItems(expected).stream().noneMatch(stack -> stack.is(item))) {
					continue;
				}

				BlockState state = minecraft.level.getBlockState(pos);

				// An unfinished block of the same kind is a gap too, such as the first half of a double slab.
				if (!PlacementCheck.isBuilt(state, expected) && (state.canBeReplaced() || state.getBlock() == expected.getBlock())) {
					found.add(pos.immutable());
				}
			}
		}

		found.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));
		return List.copyOf(found.subList(0, Math.min(found.size(), MAX_BOXES)));
	}
}
