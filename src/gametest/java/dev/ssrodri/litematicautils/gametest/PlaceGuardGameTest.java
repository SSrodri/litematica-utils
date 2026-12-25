package dev.ssrodri.litematicautils.gametest;

import dev.ssrodri.litematicautils.ConfigGui;
import dev.ssrodri.litematicautils.Configs;
import fi.dy.masa.litematica.config.Configs.Visuals;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Places real blocks with the use key next to a schematic and checks the result on the server. */
public final class PlaceGuardGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("PlaceGuardGameTest");

	// A row on the floor in front of the player, who looks south.
	private static final BlockPos STONE = new BlockPos(-3, 100, 2);
	private static final BlockPos AIR = new BlockPos(-2, 100, 2);
	private static final BlockPos STAIRS_SOUTH = new BlockPos(-1, 100, 2);
	private static final BlockPos STAIRS_NORTH = new BlockPos(0, 100, 2);
	private static final BlockPos WALL_TORCH = new BlockPos(1, 100, 2);
	private static final BlockPos DOUBLE_SLAB = new BlockPos(2, 100, 2);
	private static final BlockPos OUTSIDE = new BlockPos(0, 100, 3);

	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"place".equals(System.getenv().getOrDefault("BREAK_GUARD_TEST", "place"))) {
			return;
		}

		this.context = context;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			this.command("fill -8 99 -8 8 99 8 minecraft:bedrock");
			this.command("tp @a 0.5 100 0.5 0 0");
			context.waitTicks(40);
			this.command("setblock 1 100 3 minecraft:stone");
			this.command("setblock -3 100 2 minecraft:stone");
			this.command("setblock -1 100 2 minecraft:oak_stairs[facing=south]");
			this.command("setblock 0 100 2 minecraft:oak_stairs[facing=north]");
			this.command("setblock 1 100 2 minecraft:wall_torch[facing=north]");
			this.command("setblock 2 100 2 minecraft:smooth_stone_slab[type=double]");
			context.waitTicks(10);
			SchematicPlacement placement = this.place();
			context.waitFor(minecraft -> SchematicWorldHandler.getSchematicWorld().getBlockState(STONE).is(Blocks.STONE));

			for (String mode : new String[] {"survival", "creative"}) {
				this.command("gamemode " + mode + " @a");
				this.testCases(mode);
			}

			this.setRendering(false);
			this.testCases("rendering off");
			this.setRendering(true);
			context.waitTicks(12);
			this.testPackets();
			this.testChest();
			this.testToggle();
			this.testConfig();

			context.runOnClient(minecraft -> placement.setEnabled(false));
			context.waitTicks(12);
			this.expect("disabled placement: any block", "andesite", STONE, true);
			context.runOnClient(minecraft -> DataManager.getSchematicPlacementManager().removeSchematicPlacement(placement));
			context.waitTicks(12);
			this.expect("no schematic: any block", "andesite", STONE, true);
		}

		LOGGER.info("ALL PLACE GUARD CHECKS PASSED");
	}

	private void testCases(String mode) {
		this.expect(mode + ": right block", "stone", STONE, true);
		this.expect(mode + ": wrong block", "andesite", STONE, false);
		this.expect(mode + ": right direction", "oak_stairs", STAIRS_SOUTH, true);
		this.expect(mode + ": wrong direction", "oak_stairs", STAIRS_NORTH, false);
		this.expect(mode + ": block where the schematic has air", "stone", AIR, false);
		this.expect(mode + ": block outside the schematic", "andesite", OUTSIDE, true);
		this.expect(mode + ": torch on the floor instead of the wall", "torch", WALL_TORCH, false);

		this.reset("torch");
		this.click(1.5, 100.5, 3.0);
		this.check(mode + ": torch on the wall is placed", this.state(WALL_TORCH).is(Blocks.WALL_TORCH));

		this.reset("smooth_stone_slab");
		this.click(2.5, 100.0, 2.5);
		this.check(mode + ": first half of a double slab is placed", this.state(DOUBLE_SLAB).is(Blocks.SMOOTH_STONE_SLAB));
		this.click(2.5, 100.5, 2.5);
		BlockState full = this.context.computeOnClient(minecraft -> SchematicWorldHandler.getSchematicWorld().getBlockState(DOUBLE_SLAB));
		BlockState built = this.state(DOUBLE_SLAB);
		this.check(mode + ": second half of a double slab is placed, " + built, built.toString().contains("type=double")
				&& (full.isAir() || full == built));
	}

	private void testPackets() {
		this.reset("andesite");
		PacketLog.drain();
		this.click(-2.5, 100.0, 2.5);
		List<String> packets = PacketLog.drain();
		this.context.takeScreenshot("wrong_block");
		this.check("a blocked placement sends nothing, sent " + packets, packets.isEmpty());
	}

	private void testChest() {
		this.reset("andesite");
		this.command("setblock -2 100 2 minecraft:chest");
		this.context.waitTicks(3);
		this.click(-1.5, 100.875, 2.5);
		this.context.waitForScreen(ContainerScreen.class);
		this.check("a chest still opens with a wrong block in the hand", true);
		this.context.setScreen(() -> null);
		this.context.waitTicks(3);
	}

	private void testToggle() {
		this.check("enabled at the start", Configs.PLACE_GUARD.getBooleanValue());
		this.context.getInput().pressKey(GLFW.GLFW_KEY_K);
		this.context.waitTicks(3);
		this.check("the key only turns this guard off", !Configs.PLACE_GUARD.getBooleanValue() && Configs.BREAK_GUARD.getBooleanValue());
		this.expect("off: wrong block", "andesite", STONE, true);
		this.context.getInput().pressKey(GLFW.GLFW_KEY_K);
		this.context.waitTicks(3);
		this.expect("on again: wrong block", "andesite", STONE, false);
	}

	private void testConfig() {
		this.context.runOnClient(minecraft -> Configs.PLACE_GUARD_EMPTY.setBooleanValue(false));
		this.expect("empty spaces allowed: block where the schematic has air", "stone", AIR, true);
		this.expect("empty spaces allowed: wrong block", "andesite", STONE, false);
		this.context.runOnClient(minecraft -> Configs.PLACE_GUARD_EMPTY.setBooleanValue(true));

		// Both in the same tick: MaLiLib drops keys that are not really held down on the keyboard.
		this.context.getInput().holdKey(GLFW.GLFW_KEY_M);
		this.context.getInput().holdKey(GLFW.GLFW_KEY_U);
		this.context.getInput().releaseKey(GLFW.GLFW_KEY_U);
		this.context.getInput().releaseKey(GLFW.GLFW_KEY_M);
		this.context.waitForScreen(ConfigGui.class);
		this.context.waitTicks(5);
		this.context.takeScreenshot("config");
		this.check("M + U opens the config screen", true);
		this.context.setScreen(() -> null);

		this.context.runOnClient(minecraft -> {
			Configs handler = new Configs();
			Configs.PLACE_GUARD.setBooleanValue(false);
			Configs.PLACE_GUARD.getKeybind().setValueFromString("L");
			handler.save();
			Configs.PLACE_GUARD.resetToDefault();
			handler.load();
			this.check("settings survive saving and loading", !Configs.PLACE_GUARD.getBooleanValue()
					&& Configs.PLACE_GUARD.getKeybind().getStringValue().equals("L"));
			Configs.PLACE_GUARD.resetToDefault();
			handler.save();
		});
	}

	/** Clicks on the floor below a position with an item in the hand. */
	private void expect(String name, String item, BlockPos pos, boolean placed) {
		this.reset(item);
		this.click(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		this.check(name + (placed ? " is placed" : " is stopped"), !this.state(pos).isAir() == placed);
	}

	private void reset(String item) {
		this.command("fill -3 100 2 2 100 2 minecraft:air");
		this.command("setblock 0 100 3 minecraft:air");
		this.command("clear @a");
		this.command("item replace entity @a weapon.mainhand with minecraft:" + item + " 8");
		this.command("tp @a 0.5 100 0.5 0 0");
		this.context.waitTicks(6);
	}

	private void click(double x, double y, double z) {
		double dx = x - 0.5;
		double dz = z - 0.5;
		double dy = y - 101.62;
		this.context.getInput().lookAt(
				(float) Math.toDegrees(Math.atan2(-dx, dz)), (float) Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz))));
		this.context.waitTicks(2);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(5);
	}

	private BlockState state(BlockPos pos) {
		BlockState server = this.world.getServer().computeOnServer(minecraft -> minecraft.overworld().getBlockState(pos));
		BlockState client = this.context.computeOnClient(minecraft -> minecraft.level.getBlockState(pos));

		if (server != client) {
			throw new AssertionError("FAILED: client has " + client + " and server has " + server + " at " + pos);
		}

		return server;
	}

	private SchematicPlacement place() {
		return this.context.computeOnClient(minecraft -> {
			AreaSelection area = new AreaSelection();
			area.addSubRegionBox(new Box(STONE, DOUBLE_SLAB, "main"), false);
			LitematicaSchematic schematic = LitematicaSchematic.createFromWorld(
					minecraft.level, area, new LitematicaSchematic.SchematicSaveInfo(false, false), "test", message -> LOGGER.info(message));
			SchematicPlacement placement = SchematicPlacement.createFor(schematic, area.getEffectiveOrigin(), "test", true, true);
			DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
			return placement;
		});
	}

	private void setRendering(boolean enabled) {
		this.context.runOnClient(minecraft -> {
			Visuals.ENABLE_RENDERING.setBooleanValue(enabled);
			DataManager.getSchematicPlacementManager().onToggleMainRendering(enabled);
		});
		this.context.waitTicks(12);
	}

	private void command(String command) {
		this.world.getServer().runCommand(command);
	}

	private void check(String name, boolean passed) {
		if (!passed) {
			throw new AssertionError("FAILED: " + name);
		}

		LOGGER.info("PASS: {}", name);
	}
}
