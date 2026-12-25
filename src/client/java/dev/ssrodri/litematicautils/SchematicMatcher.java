package dev.ssrodri.litematicautils;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement.RequiredEnabled;
import fi.dy.masa.litematica.util.SchematicUtils;
import fi.dy.masa.litematica.world.ChunkSchematic;
import fi.dy.masa.litematica.world.ChunkSchematicState;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/** Looks up what the enabled Litematica placements want at a position. */
public final class SchematicMatcher {
	private SchematicMatcher() {
	}

	/** Whether an enabled placement has exactly this state here. Air in the schematic never matches. */
	public static boolean matches(BlockPos pos, BlockState state) {
		return !state.isAir() && expectedState(pos) == state;
	}

	/** The state the schematic has here, which can be air, or null outside of every enabled placement. */
	public static @Nullable BlockState expectedState(BlockPos pos) {
		List<SchematicPlacement> placements = DataManager.getSchematicPlacementManager().getAllSchematicsPlacements();

		if (placements.isEmpty()) {
			return null;
		}

		WorldSchematic world = SchematicWorldHandler.getSchematicWorld();
		ChunkSchematic chunk = world == null ? null : world.getChunkSource().getChunkIfExists(pos.getX() >> 4, pos.getZ() >> 4);
		boolean filled = chunk != null && chunk.getState().atLeast(ChunkSchematicState.FILLED);

		if (filled && !chunk.getBlockState(pos).isAir()) {
			return chunk.getBlockState(pos);
		}

		// Litematica's world cannot tell air in a schematic from being outside of it. It is also empty while
		// the main rendering is off and while a chunk is rebuilt, so the placements themselves are read here.
		BlockState expected = null;

		for (SchematicPlacement placement : placements) {
			if (!placement.isEnabled()) {
				continue;
			}

			for (var entry : placement.getSubRegionBoxes(RequiredEnabled.PLACEMENT_ENABLED).entrySet()) {
				if (!entry.getValue().toVanilla().isInside(pos)) {
					continue;
				}

				BlockState state = filled ? Blocks.AIR.defaultBlockState() : stateInRegion(placement, entry.getKey(), pos);

				if (state != null && (expected == null || !state.isAir())) {
					expected = state;
				}
			}
		}

		return expected;
	}

/** One box of an enabled placement. */
public record Region(SchematicPlacement placement, String name, BoundingBox box) {
}

public static List<Region> regions() {
	List<Region> regions = new ArrayList<>();

	for (SchematicPlacement placement : DataManager.getSchematicPlacementManager().getAllSchematicsPlacements()) {
		if (placement.isEnabled()) {
			placement.getSubRegionBoxes(RequiredEnabled.PLACEMENT_ENABLED)
					.forEach((name, box) -> regions.add(new Region(placement, name, box.toVanilla())));
		}
	}

	return regions;
}

/** What a region has at a position inside of it. The faster choice for looking at many positions. */
public static @Nullable BlockState stateIn(Region region, BlockPos pos) {
	WorldSchematic world = SchematicWorldHandler.getSchematicWorld();
	ChunkSchematic chunk = world == null ? null : world.getChunkSource().getChunkIfExists(pos.getX() >> 4, pos.getZ() >> 4);

	return chunk != null && chunk.getState().atLeast(ChunkSchematicState.FILLED)
			? chunk.getBlockState(pos)
			: stateInRegion(region.placement(), region.name(), pos);
}

private static @Nullable BlockState stateInRegion(SchematicPlacement placement, String region, BlockPos pos) {
		LitematicaBlockStateContainer container = placement.getSchematic().getSubRegionContainer(region);
		SubRegionPlacement regionPlacement = placement.getRelativeSubRegionPlacement(region);

		if (container == null || regionPlacement == null) {
			return null;
		}

		BlockPos local = SchematicUtils.getSchematicContainerPositionFromWorldPosition(
				pos, placement.getSchematic(), region, placement, regionPlacement, container);

		if (local == null) {
			return null;
		}

		// The same order Litematica uses when it fills its world.
		Rotation rotation = placement.getRotation();
		Mirror regionMirror = regionPlacement.getMirror();

		if (regionMirror != Mirror.NONE && (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90)) {
			regionMirror = regionMirror == Mirror.FRONT_BACK ? Mirror.LEFT_RIGHT : Mirror.FRONT_BACK;
		}

		return container.get(local.getX(), local.getY(), local.getZ())
				.mirror(placement.getMirror())
				.mirror(regionMirror)
				.rotate(rotation.getRotated(regionPlacement.getRotation()));
	}
}
