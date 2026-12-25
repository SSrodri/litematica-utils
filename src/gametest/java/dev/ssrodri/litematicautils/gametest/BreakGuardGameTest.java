package dev.ssrodri.litematicautils.gametest;

import dev.ssrodri.litematicautils.Configs;
import dev.ssrodri.litematicautils.SchematicMatcher;
import fi.dy.masa.litematica.config.Configs.Visuals;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Breaks real blocks with the attack key in a real world and checks the result on the server. */
public final class BreakGuardGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("BreakGuardGameTest");

	// A row in front of the player. The schematic covers all of it, and nothing above it.
	private static final BlockPos CORRECT = new BlockPos(-2, 101, 3);
	private static final BlockPos WRONG_BLOCK = new BlockPos(-1, 101, 3);
	private static final BlockPos WRONG_STATE = new BlockPos(0, 101, 3);
	private static final BlockPos EXTRA = new BlockPos(1, 101, 3);
	private static final BlockPos CORRECT_2 = new BlockPos(2, 101, 3);
	private static final BlockPos OUTSIDE = new BlockPos(0, 102, 3);

	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		if ("break".equals(System.getenv().getOrDefault("BREAK_GUARD_TEST", "break"))) {
			this.run(context);
		}
	}

	private void run(ClientGameTestContext context) {
		this.context = context;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			this.command("fill -8 99 -8 8 99 8 minecraft:bedrock");
			this.command("tp @a 0.5 100 0.5 0 0");
			context.waitTicks(40);

			this.command("fill -2 101 3 2 101 3 minecraft:stone");
			this.command("setblock 0 101 3 minecraft:quartz_pillar[axis=x]");
			this.command("setblock 1 101 3 minecraft:air");
			context.waitTicks(10);
			SchematicPlacement placement = this.place(CORRECT, CORRECT_2);
			context.waitFor(minecraft -> SchematicWorldHandler.getSchematicWorld().getBlockState(CORRECT).is(Blocks.STONE));

			for (String mode : new String[] {"survival", "creative"}) {
				this.command("gamemode " + mode + " @a");
				this.testCases(mode);
				this.testDragging(mode);
				this.testPackets(mode);
			}

			this.testAbortsProgress();
			this.testToggle();
			this.testRenderingOff();
			this.testInactive(placement);
			this.testTransforms();
		}

		LOGGER.info("ALL BREAK GUARD CHECKS PASSED");
	}

	private void testCases(String mode) {
		this.expect(mode + ": correct block", CORRECT, false);
		this.expect(mode + ": second correct block", CORRECT_2, false);
		this.expect(mode + ": wrong block", WRONG_BLOCK, true);
		this.expect(mode + ": wrong state", WRONG_STATE, true);
		this.expect(mode + ": extra block", EXTRA, true);
		this.expect(mode + ": outside the schematic", OUTSIDE, true);
	}

	/** Keeps the button down while the crosshair moves over the whole row. */
	private void testDragging(String mode) {
		this.reset();
		this.context.getInput().lookAt(EXTRA);
		this.context.waitTick();
		this.context.getInput().holdKey(options -> options.keyAttack);

		for (BlockPos pos : new BlockPos[] {EXTRA, CORRECT_2, WRONG_STATE, WRONG_BLOCK, CORRECT, OUTSIDE}) {
			this.context.getInput().lookAt(pos);
			this.context.waitTicks(18);
		}

		this.context.getInput().releaseKey(options -> options.keyAttack);
		this.context.waitTicks(5);
		this.check(mode + ": dragging keeps the correct blocks", !this.isBroken(CORRECT) && !this.isBroken(CORRECT_2));
		for (BlockPos pos : new BlockPos[] {EXTRA, WRONG_STATE, WRONG_BLOCK, OUTSIDE}) {
			this.check(mode + ": dragging breaks " + pos.toShortString(), this.isBroken(pos));
		}
	}

	/** A blocked click must look like a click on air, and moving onto a protected block like letting go of the button. */
	private void testPackets(String mode) {
		this.reset();
		this.context.getInput().lookAt(CORRECT);
		this.context.waitTicks(2);
		PacketLog.drain();
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 15);
		this.context.waitTicks(2);
		List<String> blocked = PacketLog.drain();
		this.check(mode + ": a blocked click only swings once, sent " + blocked, blocked.equals(List.of("SWING")));

		if (mode.equals("survival")) {
			this.command("setblock 1 101 3 minecraft:obsidian");
			this.context.waitTicks(3);
			this.context.getInput().lookAt(EXTRA);
			this.context.waitTicks(2);
			PacketLog.drain();
			this.context.getInput().holdKey(options -> options.keyAttack);
			this.context.waitTicks(8);
			this.context.getInput().lookAt(CORRECT_2);
			this.context.waitTicks(8);
			this.context.getInput().releaseKey(options -> options.keyAttack);
			this.context.waitTicks(2);
			List<String> moved = PacketLog.drain().stream().filter(packet -> !packet.equals("SWING")).toList();
			this.check("moving onto a correct block sends one start and one abort, sent " + moved, moved.equals(List.of(
					"START_DESTROY_BLOCK " + EXTRA.toShortString(), "ABORT_DESTROY_BLOCK " + EXTRA.toShortString())));
		}
	}

	private void testAbortsProgress() {
		this.command("gamemode survival @a");
		this.reset();
		this.command("setblock 1 101 3 minecraft:obsidian");
		this.context.waitTicks(5);
		this.context.getInput().lookAt(EXTRA);
		this.context.waitTick();
		this.context.getInput().holdKey(options -> options.keyAttack);
		this.context.waitTicks(10);
		this.check("mining an extra block starts", this.context.computeOnClient(minecraft -> minecraft.gameMode.isDestroying()));
		this.context.getInput().lookAt(CORRECT_2);
		this.context.waitTicks(3);
		this.check("moving onto a correct block stops mining", !this.context.computeOnClient(minecraft -> minecraft.gameMode.isDestroying()));
		this.context.getInput().releaseKey(options -> options.keyAttack);
	}

	private void testToggle() {
		this.check("enabled at the start", Configs.BREAK_GUARD.getBooleanValue());
		this.context.getInput().pressKey(GLFW.GLFW_KEY_J);
		this.context.waitTicks(3);
		this.context.takeScreenshot("toggle_off");
		this.check("the key turns it off", !Configs.BREAK_GUARD.getBooleanValue());
		this.expect("off: correct block", CORRECT, true);
		this.context.getInput().pressKey(GLFW.GLFW_KEY_J);
		this.context.waitTicks(3);
		this.context.takeScreenshot("toggle_on");
		this.check("the key turns it on", Configs.BREAK_GUARD.getBooleanValue());
		this.expect("on again: correct block", CORRECT, false);
	}

	private void testRenderingOff() {
		this.setRendering(false);
		this.check("Litematica empties its world without rendering", this.context.computeOnClient(
				minecraft -> SchematicWorldHandler.getSchematicWorld().getBlockState(CORRECT).isAir()));
		this.testCases("rendering off");
		this.setRendering(true);
		this.context.waitFor(minecraft -> SchematicWorldHandler.getSchematicWorld().getBlockState(CORRECT).is(Blocks.STONE));
	}

	private void testInactive(SchematicPlacement placement) {
		this.context.runOnClient(minecraft -> placement.setEnabled(false));
		this.context.waitTicks(12);
		this.expect("disabled placement: correct block", CORRECT, true);
		this.context.runOnClient(minecraft -> placement.setEnabled(true));
		this.context.waitTicks(12);
		this.expect("enabled placement: correct block", CORRECT, false);
		this.context.runOnClient(minecraft -> manager().removeSchematicPlacement(placement));
		this.context.waitTicks(12);

		for (String mode : new String[] {"survival", "creative"}) {
			this.command("gamemode " + mode + " @a");
			this.expect("no schematic, " + mode + ": block", CORRECT, true);
		}
	}

	/** The lookup used without rendering must agree with Litematica's own world for every rotation and mirror. */
	private void testTransforms() {
		BlockPos from = new BlockPos(-4, 100, 5);
		BlockPos to = new BlockPos(-2, 101, 6);
		this.command("setblock -4 100 5 minecraft:oak_stairs[facing=east]");
		this.command("setblock -3 100 5 minecraft:oak_stairs[facing=north,half=top]");
		this.command("setblock -2 100 6 minecraft:oak_log[axis=x]");
		this.command("setblock -4 101 6 minecraft:gold_block");
		this.context.waitTicks(10);
		SchematicPlacement placement = this.place(from, to);

		for (Rotation rotation : Rotation.values()) {
			for (Mirror mirror : Mirror.values()) {
				String name = rotation + "/" + mirror;
				this.context.runOnClient(minecraft -> {
					placement.setRotation(rotation, null);
					placement.setMirror(mirror, null);
				});
				this.context.waitTicks(12);
				Map<BlockPos, BlockState> expected = this.context.computeOnClient(minecraft -> {
					Map<BlockPos, BlockState> states = new HashMap<>();

					for (BlockPos pos : BlockPos.betweenClosed(-12, 98, -4, 8, 104, 14)) {
						BlockState state = SchematicWorldHandler.getSchematicWorld().getBlockState(pos);

						if (!state.isAir()) {
							states.put(pos.immutable(), state);
						}
					}

					return states;
				});
				this.check(name + " has 4 blocks, found " + expected.size(), expected.size() == 4);
				this.setRendering(false);
				this.context.runOnClient(minecraft -> {
					for (BlockPos pos : BlockPos.betweenClosed(-12, 98, -4, 8, 104, 14)) {
						BlockState state = expected.get(pos);

						if (state == null) {
							check(name + " free at " + pos, !SchematicMatcher.matches(pos, Blocks.GOLD_BLOCK.defaultBlockState()), false);
						} else {
							check(name + " match at " + pos, SchematicMatcher.matches(pos, state), false);
							check(name + " mismatch at " + pos, !SchematicMatcher.matches(pos, Blocks.DIRT.defaultBlockState()), false);
						}
					}
				});
				this.setRendering(true);
				this.context.waitTicks(12);
			}
		}

		this.check("lookup without rendering agrees for every rotation and mirror", true);
	}

	private SchematicPlacement place(BlockPos from, BlockPos to) {
		return this.context.computeOnClient(minecraft -> {
			AreaSelection area = new AreaSelection();
			area.addSubRegionBox(new Box(from, to, "main"), false);
			LitematicaSchematic schematic = LitematicaSchematic.createFromWorld(
					minecraft.level, area, new LitematicaSchematic.SchematicSaveInfo(false, false), "test", message -> LOGGER.info(message));
			SchematicPlacement placement = SchematicPlacement.createFor(schematic, area.getEffectiveOrigin(), "test", true, true);
			manager().addSchematicPlacement(placement, false);
			return placement;
		});
	}

	private void setRendering(boolean enabled) {
		this.context.runOnClient(minecraft -> {
			// What the hotkey of Litematica (M + R) does.
			Visuals.ENABLE_RENDERING.setBooleanValue(enabled);
			manager().onToggleMainRendering(enabled);
		});
		this.context.waitTicks(12);
	}

	/** Puts the row into its starting state: two correct blocks, and one of each kind that may be broken. */
	private void reset() {
		this.command("clear @a");
		this.command("item replace entity @a weapon.mainhand with minecraft:diamond_pickaxe");
		this.command("setblock -2 101 3 minecraft:stone");
		this.command("setblock -1 101 3 minecraft:andesite");
		this.command("setblock 0 101 3 minecraft:quartz_pillar[axis=z]");
		this.command("setblock 1 101 3 minecraft:stone");
		this.command("setblock 2 101 3 minecraft:stone");
		this.command("setblock 0 102 3 minecraft:stone");
		this.command("tp @a 0.5 100 0.5 0 0");
		this.context.waitTicks(10);
	}

	/** Holds the attack key on one block, long enough to break any of them. */
	private void expect(String name, BlockPos pos, boolean broken) {
		this.reset();
		this.context.getInput().lookAt(pos);
		this.context.waitTick();
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 15);
		this.context.waitTicks(5);
		this.check(name + (broken ? " breaks" : " stays"), this.isBroken(pos) == broken);
	}

	/** Checks both sides, so that a block that only disappears on the client does not count. */
	private boolean isBroken(BlockPos pos) {
		boolean server = this.world.getServer().computeOnServer(minecraft -> minecraft.overworld().getBlockState(pos).isAir());
		boolean client = this.context.computeOnClient(minecraft -> minecraft.level.getBlockState(pos).isAir());
		check("client and server agree at " + pos, server == client, false);
		return server;
	}

	private void command(String command) {
		this.world.getServer().runCommand(command);
	}

	private static SchematicPlacementManager manager() {
		return DataManager.getSchematicPlacementManager();
	}

	private void check(String name, boolean passed) {
		check(name, passed, true);
	}

	private static void check(String name, boolean passed, boolean log) {
		if (!passed) {
			throw new AssertionError("FAILED: " + name);
		}

		if (log) {
			LOGGER.info("PASS: {}", name);
		}
	}
}
