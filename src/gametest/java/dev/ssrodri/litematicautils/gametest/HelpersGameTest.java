package dev.ssrodri.litematicautils.gametest;

import dev.ssrodri.litematicautils.Configs;
import dev.ssrodri.litematicautils.HeldBlockHighlight;
import dev.ssrodri.litematicautils.InfoPanel;
import dev.ssrodri.litematicautils.ItemHighlight;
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
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The pick block, the highlights, the progress, the material warning and the chest contents. */
public final class HelpersGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("HelpersGameTest");
	private static final BlockPos FROM = new BlockPos(-1, 100, 3);
	private static final BlockPos TO = new BlockPos(1, 101, 3);

	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"helpers".equals(System.getenv("BREAK_GUARD_TEST"))) {
			return;
		}

		this.context = context;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			this.command("fill -8 99 -8 8 99 8 minecraft:bedrock");
			this.command("gamemode survival @a");
			this.command("tp @a 0.5 100 0.5 0 0");
			context.waitTicks(40);
			// Layer 1 is stone, oak log, stone. Layer 2 is three stone.
			this.command("fill -1 100 3 1 101 3 minecraft:stone");
			this.command("setblock 0 100 3 minecraft:oak_log");
			context.waitTicks(10);
			SchematicPlacement placement = this.place();
			context.waitFor(minecraft -> SchematicWorldHandler.getSchematicWorld().getBlockState(TO).is(Blocks.STONE));
			this.command("fill -1 100 3 1 101 3 minecraft:air");

			this.testPick();
			this.testWrongBlock();
			this.testHeldHighlight();
			this.testMaterialAndChest();
			this.testProgress();

			context.runOnClient(minecraft -> placement.setEnabled(false));
			context.waitTicks(30);
			this.check("nothing is shown without a placement, " + this.panel(), this.panel().isEmpty() && this.gaps().isEmpty());
		}

		LOGGER.info("ALL HELPER CHECKS PASSED");
	}

	private void testPick() {
		// The log of the schematic is straight ahead.
		this.give("hotbar.0 andesite 1", "hotbar.4 oak_log 5");
		this.look(0.5, 100.5, 3.0);
		PacketLog.drain();
		this.middleClick();
		List<String> packets = PacketLog.drain();
		this.check("picking an item in the hotbar only selects its slot, sent " + packets, packets.equals(List.of("SLOT 4")));

		this.middleClick();
		packets = PacketLog.drain();
		this.check("picking it again sends nothing, sent " + packets, packets.isEmpty());

		this.give("hotbar.0 andesite 1", "inventory.5 oak_log 5");
		this.look(0.5, 100.5, 3.0);
		PacketLog.drain();
		this.middleClick();
		packets = PacketLog.drain();
		this.context.takeScreenshot("pick_inventory");
		this.check("picking an item in the inventory sends nothing, sent " + packets, packets.isEmpty());
		this.checkHighlight("picked item");

		this.context.runOnClient(minecraft -> Configs.SAFE_PICK_BLOCK.setBooleanValue(false));
		this.middleClick();
		packets = PacketLog.drain();
		this.check("with the option off, Litematica clicks in the closed inventory, sent " + packets, packets.contains("CONTAINER_CLICK"));
		this.context.runOnClient(minecraft -> Configs.SAFE_PICK_BLOCK.setBooleanValue(true));

		this.give("hotbar.0 andesite 1");
		this.look(0.5, 100.5, 3.0);
		PacketLog.drain();
		this.middleClick();
		packets = PacketLog.drain();
		this.check("picking an item that is not carried sends nothing, sent " + packets, packets.isEmpty());
	}

	private void testWrongBlock() {
		this.give("hotbar.0 andesite 1", "inventory.5 oak_log 5");
		this.look(0.5, 100.0, 3.5);
		PacketLog.drain();
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(4);
		List<String> packets = PacketLog.drain();
		this.context.takeScreenshot("wrong_block_inventory");
		this.check("a wrong block sends nothing, sent " + packets, packets.isEmpty());
		this.checkHighlight("item for a wrong block");
	}

	/** Opens the inventory: marked at once, still marked after 2 seconds and not after 4. */
	private void checkHighlight(String name) {
		this.context.waitTicks(20);
		this.context.getInput().pressKey(options -> options.keyInventory);
		this.context.waitForScreen(InventoryScreen.class);
		this.context.waitTicks(3);
		this.context.takeScreenshot("highlight");
		this.check(name + " is highlighted", this.marked() == 1);
		this.sleep(1500);
		this.check(name + " is still highlighted", this.marked() == 1);
		this.sleep(2000);
		this.check(name + " is no longer highlighted after 3 seconds", this.marked() == 0);
		this.context.setScreen(() -> null);
		this.context.waitTicks(3);
		PacketLog.drain();
	}

	private void testHeldHighlight() {
		this.give("hotbar.0 oak_log 5");
		this.check("a log has one gap, " + this.gaps(), this.gaps().equals(List.of(new BlockPos(0, 100, 3))));
		this.give("hotbar.0 stone 64");
		this.look(0.5, 101.0, 3.5);
		this.context.takeScreenshot("held_block");
		this.check("stone has five gaps, " + this.gaps(), this.gaps().size() == 5);
		this.give("hotbar.0 andesite 5");
		this.check("andesite has none", this.gaps().isEmpty());

		// Away from the schematic on one, two and three axes. This once froze the game.
		this.give("hotbar.0 stone 64");

		for (String far : new String[] {"40 100 0", "0 140 0", "0 100 -40", "40 140 0", "40 100 40", "0 140 40", "-40 140 -40", "12 100 3"}) {
			this.command("tp @a " + far);
			this.context.waitTicks(10);
			this.check("no gaps from far away at " + far, this.gaps().isEmpty());
		}

		this.command("tp @a 0.5 100 0.5 0 0");
		this.context.waitTicks(10);
		this.check("the gaps are back up close", this.gaps().size() == 5);
	}

	private void testMaterialAndChest() {
		this.command("setblock 3 100 2 minecraft:chest");
		this.command("item replace block 3 100 2 container.0 with minecraft:stone 64");
		this.command("item replace block 3 100 2 container.1 with minecraft:stone 6");
		this.command("item replace block 3 100 2 container.2 with minecraft:dirt 6");
		this.give("hotbar.0 stone 3");
		this.expectLine("low material", "3 Stone left, 5 still needed");
		this.check("an unopened chest is not known, " + this.panel(), this.panel().stream().noneMatch(line -> line.contains("chest")));

		this.look(3.5, 100.5, 2.2);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitForScreen(ContainerScreen.class);
		this.context.waitTicks(15);
		PacketLog.drain();
		this.context.setScreen(() -> null);
		this.context.waitTicks(20);
		this.expectLine("chest with the material", "1 stack + 6 in a chest, 4 blocks away");
		this.expectLine("contents of the chest in view", "Stone: 1 stack + 6");
		this.check("dirt is not listed", this.panel().stream().noneMatch(line -> line.contains("Dirt")));
		this.context.takeScreenshot("panel");

		this.command("setblock 3 100 2 minecraft:air");
		this.context.waitTicks(20);
		this.check("a removed chest is forgotten, " + this.panel(), this.panel().stream().noneMatch(line -> line.contains("chest")));

		this.give("hotbar.0 stone 40");
		this.check("no warning with enough material, " + this.panel(), this.panel().stream().noneMatch(line -> line.contains("left")));
	}

	private void testProgress() {
		this.expectLine("nothing built", "Layer 1/2: 0%");
		this.command("setblock -1 100 3 minecraft:stone");
		this.command("setblock 0 100 3 minecraft:oak_log");
		this.expectLine("part of a layer", "Layer 1/2: 66%");
		this.expectLine("part of the total", "Total: 33%");
		this.command("setblock 1 100 3 minecraft:andesite");
		this.expectLine("a wrong block does not count", "Layer 1/2: 66%");
		this.command("setblock 1 100 3 minecraft:stone");
		this.expectLine("the next layer follows", "Layer 2/2: 0%");
		this.context.takeScreenshot("layer_done");
		this.command("fill -1 101 3 1 101 3 minecraft:stone");
		this.expectLine("finished", "Total: 100%");
		this.context.takeScreenshot("build_done");
	}

	private void expectLine(String name, String line) {
		for (int i = 0; i < 40 && !this.panel().contains(line); i++) {
			this.context.waitTicks(2);
		}

		this.check(name + ": " + line + ", panel is " + this.panel(), this.panel().contains(line));
	}

	private List<String> panel() {
		return this.context.computeOnClient(minecraft -> InfoPanel.text());
	}

	private List<BlockPos> gaps() {
		return this.context.computeOnClient(minecraft -> HeldBlockHighlight.gaps());
	}

	private int marked() {
		return this.context.computeOnClient(minecraft -> (int) minecraft.player.inventoryMenu.slots.stream().filter(ItemHighlight::isMarked).count());
	}

	private void sleep(long millis) {
		long end = System.currentTimeMillis() + millis;

		while (System.currentTimeMillis() < end) {
			this.context.waitTick();
		}
	}

	private void give(String... items) {
		this.command("clear @a");

		for (String item : items) {
			String[] parts = item.split(" ");
			this.command("item replace entity @a " + parts[0] + " with minecraft:" + parts[1] + " " + parts[2]);
		}

		this.context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(0));
		this.context.waitTicks(12);
	}

	private void middleClick() {
		this.context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
		this.context.waitTicks(4);
	}

	private void look(double x, double y, double z) {
		double dx = x - 0.5;
		double dz = z - 0.5;
		double dy = y - 101.62;
		this.context.getInput().lookAt(
				(float) Math.toDegrees(Math.atan2(-dx, dz)), (float) Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz))));
		this.context.waitTicks(3);
	}

	private SchematicPlacement place() {
		return this.context.computeOnClient(minecraft -> {
			AreaSelection area = new AreaSelection();
			area.addSubRegionBox(new Box(FROM, TO, "main"), false);
			LitematicaSchematic schematic = LitematicaSchematic.createFromWorld(
					minecraft.level, area, new LitematicaSchematic.SchematicSaveInfo(false, false), "test", message -> LOGGER.info(message));
			SchematicPlacement placement = SchematicPlacement.createFor(schematic, area.getEffectiveOrigin(), "test", true, true);
			DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
			return placement;
		});
	}

	private void command(String command) {
		this.world.getServer().runCommand(command);
	}

	private void check(String name, boolean passed) {
		if (!passed) {
			this.context.takeScreenshot("failed");
			throw new AssertionError("FAILED: " + name);
		}

		LOGGER.info("PASS: {}", name);
	}
}
