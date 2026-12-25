package dev.ssrodri.litematicautils;

import dev.ssrodri.litematicautils.SchematicMatcher.Region;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.materials.MaterialCache;
import fi.dy.masa.malilib.util.LayerMode;
import fi.dy.masa.malilib.util.position.LayerRange;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/** Compares the loaded part of the world with the schematics, a little on every tick. */
public final class BuildScan {
	private static final long NANOS_PER_TICK = 1_000_000;
	private static final int PAUSE_TICKS = 10;

	private static @Nullable BuildScan running;
	private static @Nullable Result latest;
	private static int pause;

	private final ClientLevel level;
	private final List<Region> regions;
	private final Axis axis;
	private final int firstLayer;
	private final int[] total;
	private final int[] done;
	private final boolean[] unloaded;
	private final Map<Item, Integer> missing = new HashMap<>();
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int region;
	private int x;
	private int y;
	private int z;

	private BuildScan(ClientLevel level, List<Region> regions, Axis axis) {
		this.level = level;
		this.regions = regions;
		this.axis = axis;
		int first = Integer.MAX_VALUE;
		int last = Integer.MIN_VALUE;

		for (Region entry : regions) {
			first = Math.min(first, min(entry.box(), axis));
			last = Math.max(last, max(entry.box(), axis));
		}

		this.firstLayer = first;
		this.total = new int[last - first + 1];
		this.done = new int[this.total.length];
		this.unloaded = new boolean[this.total.length];
		this.enterRegion();
	}

	/** The last complete comparison, or null while there is none. */
	public static @Nullable Result latest() {
		return latest;
	}

	static void tick(Minecraft minecraft) {
		if (minecraft.level == null || !needed()) {
			running = null;
			latest = null;
			return;
		}

		List<Region> regions = SchematicMatcher.regions();
		LayerRange range = DataManager.getRenderLayerRange();
		Axis axis = range.getLayerMode() == LayerMode.ALL ? Axis.Y : range.getAxis();

		if (latest != null && !latest.isFor(minecraft.level, regions, axis)) {
			latest = null;
		}

		if (running != null && (running.level != minecraft.level || running.axis != axis || !running.regions.equals(regions))) {
			running = null;
			pause = 0;
		}

		if (regions.isEmpty()) {
			return;
		}

		if (running == null) {
			if (pause-- > 0) {
				return;
			}

			running = new BuildScan(minecraft.level, regions, axis);
		}

		long end = System.nanoTime() + NANOS_PER_TICK;
		boolean more = true;

		while (more && System.nanoTime() < end) {
			for (int i = 0; more && i < 64; i++) {
				more = running.step();
			}
		}

		if (!more) {
			Result previous = latest;
			latest = running.result();
			running = null;
			pause = PAUSE_TICKS;

			if (previous != null && Configs.LAYER_DONE_MESSAGE.getBooleanValue()) {
				announce(minecraft, previous, latest);
			}
		}
	}

	private static boolean needed() {
		return Configs.BUILD_PROGRESS.getBooleanValue() || Configs.LAYER_DONE_MESSAGE.getBooleanValue()
				|| Configs.LOW_MATERIAL_WARNING.getBooleanValue() || Configs.CHEST_CONTENTS.getBooleanValue();
	}

	private static void announce(Minecraft minecraft, Result before, Result now) {
		for (int layer = now.total.length - 1; layer >= 0; layer--) {
			if (now.isDone(layer) && before.total[layer] == now.total[layer] && before.done[layer] < before.total[layer]) {
				int next = now.nextLayer(layer);
				minecraft.gui.hud.setOverlayMessage(next < 0
						? Component.translatable(LitematicaUtilsClient.MOD_ID + ".message.build_done")
						: Component.translatable(LitematicaUtilsClient.MOD_ID + ".message.layer_done", layer + 1, next + 1), false);
				return;
			}
		}
	}

	/** Handles one position and moves on. Returns false after the last one. */
	private boolean step() {
		Region current = this.regions.get(this.region);
		this.pos.set(this.x, this.y, this.z);

		if (!this.isInEarlierRegion()) {
			this.compare(current);
		}

		BoundingBox box = current.box();

		if (++this.x > box.maxX()) {
			this.x = box.minX();

			if (++this.z > box.maxZ()) {
				this.z = box.minZ();

				if (++this.y > box.maxY()) {
					if (++this.region >= this.regions.size()) {
						return false;
					}

					this.enterRegion();
				}
			}
		}

		return true;
	}

	private void enterRegion() {
		BoundingBox box = this.regions.get(this.region).box();
		this.x = box.minX();
		this.y = box.minY();
		this.z = box.minZ();
	}

	private boolean isInEarlierRegion() {
		for (int i = 0; i < this.region; i++) {
			if (this.regions.get(i).box().isInside(this.pos)) {
				BlockState state = SchematicMatcher.stateIn(this.regions.get(i), this.pos);

				if (state != null && !state.isAir()) {
					return true;
				}
			}
		}

		return false;
	}

	private void compare(Region current) {
		int layer = this.pos.get(this.axis) - this.firstLayer;

		if (!this.level.getChunkSource().hasChunk(this.x >> 4, this.z >> 4)) {
			this.unloaded[layer] = true;
			return;
		}

		BlockState expected = SchematicMatcher.stateIn(current, this.pos);

		if (expected == null || expected.isAir()) {
			return;
		}

		this.total[layer]++;

		if (PlacementCheck.isBuilt(this.level.getBlockState(this.pos), expected)) {
			this.done[layer]++;
		} else {
			for (ItemStack stack : MaterialCache.getInstance().getItems(expected)) {
				if (!stack.isEmpty()) {
					this.missing.merge(stack.getItem(), stack.getCount(), Integer::sum);
				}
			}
		}
	}

	private Result result() {
		return new Result(this.level, this.regions, this.axis, this.firstLayer, this.total, this.done, this.unloaded, Map.copyOf(this.missing));
	}

	private static int min(BoundingBox box, Axis axis) {
		return axis.choose(box.minX(), box.minY(), box.minZ());
	}

	private static int max(BoundingBox box, Axis axis) {
		return axis.choose(box.maxX(), box.maxY(), box.maxZ());
	}

	/** Layers are counted from 0 at the lowest one of the schematics. */
	public record Result(ClientLevel level, List<Region> regions, Axis axis, int firstLayer, int[] total, int[] done, boolean[] unloaded,
			Map<Item, Integer> missing) {
		private boolean isFor(ClientLevel level, List<Region> regions, Axis axis) {
			return this.level == level && this.axis == axis && this.regions.equals(regions);
		}

		public int missing(Item item) {
			return this.missing.getOrDefault(item, 0);
		}

		public boolean isDone(int layer) {
			return !this.unloaded[layer] && this.total[layer] > 0 && this.done[layer] == this.total[layer];
		}

		/** The layer Litematica shows, or the lowest unfinished one if it shows several. -1 if there is none. */
		public int currentLayer() {
			LayerRange range = DataManager.getRenderLayerRange();

			if (range.getLayerMode() == LayerMode.SINGLE_LAYER) {
				int layer = range.getLayerSingle() - this.firstLayer;
				return layer >= 0 && layer < this.total.length ? layer : -1;
			}

			return this.unfinishedFrom(0);
		}

		private int nextLayer(int layer) {
			int next = this.unfinishedFrom(layer + 1);
			return next < 0 ? this.unfinishedFrom(0) : next;
		}

		private int unfinishedFrom(int layer) {
			for (int i = layer; i < this.total.length; i++) {
				if (this.done[i] < this.total[i] || this.unloaded[i]) {
					return i;
				}
			}

			return -1;
		}

		public int totalBlocks() {
			return sum(this.total);
		}

		public int doneBlocks() {
			return sum(this.done);
		}

		public boolean isPartial() {
			for (boolean layer : this.unloaded) {
				if (layer) {
					return true;
				}
			}

			return false;
		}

		private static int sum(int[] values) {
			int sum = 0;

			for (int value : values) {
				sum += value;
			}

			return sum;
		}
	}
}
