package dev.ssrodri.litematicautils;

import fi.dy.masa.litematica.schematic.pickblock.SchematicPickBlockEventHandler;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.event.InitializationHandler;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.hotkeys.IKeybindManager;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class LitematicaUtilsClient implements ClientModInitializer, IKeybindProvider {
	public static final String MOD_ID = "litematica_utils";
	private static final String MOD_NAME = "Litematica Utils";

	@Override
	public void onInitializeClient() {
		InitializationHandler.getInstance().registerInitializationHandler(this::register);
	}

	private void register() {
		ConfigManager.getInstance().registerConfigHandler(MOD_ID, new Configs());
		Registry.CONFIG_SCREEN.registerConfigScreenFactory(new ModInfo(MOD_ID, MOD_NAME, ConfigGui::new));
		InputEventHandler.getKeybindManager().registerKeybindProvider(this);
		SchematicPickBlockEventHandler.getInstance().registerSchematicPickBlockEventListener(new SafePickBlock());
		RenderEventHandler.getInstance().registerInGameGuiRenderer(new InfoPanel());
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			ChestMemory.tick(minecraft);
			BuildScan.tick(minecraft);
			HeldBlockHighlight.tick(minecraft);
			InfoPanel.tick(minecraft);
		});
		Configs.OPEN_CONFIG_GUI.getKeybind().setCallback((action, key) -> {
			GuiBase.openGui(new ConfigGui());
			return true;
		});
	}

	@Override
	public void addKeysToMap(IKeybindManager manager) {
		for (IHotkey hotkey : Configs.HOTKEYS) {
			manager.addKeybindToMap(hotkey.getKeybind());
		}
	}

	@Override
	public void addHotkeys(IKeybindManager manager) {
		manager.addHotkeysForCategory(MOD_NAME, MOD_ID + ".hotkeys.category.generic_hotkeys", Configs.HOTKEYS);
	}
}
