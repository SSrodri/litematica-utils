package dev.ssrodri.litematicautils;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class ConfigGui extends GuiConfigsBase {
	public ConfigGui() {
		super(10, 30, LitematicaUtilsClient.MOD_ID, null, LitematicaUtilsClient.MOD_ID + ".gui.title.configs",
				FabricLoader.getInstance().getModContainer(LitematicaUtilsClient.MOD_ID).orElseThrow().getMetadata().getVersion());
	}

	@Override
	public List<ConfigOptionWrapper> getConfigs() {
		return ConfigOptionWrapper.createFor(Configs.OPTIONS);
	}

	@Override
	protected boolean useKeybindSearch() {
		return true;
	}
}
