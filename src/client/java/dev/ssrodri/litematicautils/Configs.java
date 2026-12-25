package dev.ssrodri.litematicautils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.HudAlignment;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.data.json.JsonUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The settings, stored by MaLiLib in config/litematica_utils.json. */
public final class Configs implements IConfigHandler {
	private static final String PREFIX = LitematicaUtilsClient.MOD_ID + ".config";
	private static final String CATEGORY = "Generic";

	public static final ConfigBooleanHotkeyed BREAK_GUARD = new ConfigBooleanHotkeyed("breakGuard", true, "J").apply(PREFIX);
	public static final ConfigBooleanHotkeyed PLACE_GUARD = new ConfigBooleanHotkeyed("placeGuard", true, "K").apply(PREFIX);
	public static final ConfigBoolean PLACE_GUARD_EMPTY = new ConfigBoolean("placeGuardEmptySpaces", true).apply(PREFIX);
public static final ConfigBoolean HIGHLIGHT_MISSING_ITEM = new ConfigBoolean("highlightMissingItem", true).apply(PREFIX);
public static final ConfigBoolean SAFE_PICK_BLOCK = new ConfigBoolean("safePickBlock", true).apply(PREFIX);
public static final ConfigBooleanHotkeyed HIGHLIGHT_HELD_BLOCK = new ConfigBooleanHotkeyed("highlightHeldBlock", true, "").apply(PREFIX);
public static final ConfigInteger HIGHLIGHT_HELD_RANGE = new ConfigInteger("highlightHeldBlockRange", 8, 1, 16).apply(PREFIX);
public static final ConfigBooleanHotkeyed BUILD_PROGRESS = new ConfigBooleanHotkeyed("buildProgress", true, "").apply(PREFIX);
public static final ConfigBoolean LAYER_DONE_MESSAGE = new ConfigBoolean("layerDoneMessage", true).apply(PREFIX);
public static final ConfigBoolean LOW_MATERIAL_WARNING = new ConfigBoolean("lowMaterialWarning", true).apply(PREFIX);
public static final ConfigInteger LOW_MATERIAL_AMOUNT = new ConfigInteger("lowMaterialAmount", 16, 0, 2304).apply(PREFIX);
public static final ConfigBoolean CHEST_CONTENTS = new ConfigBoolean("chestContents", true).apply(PREFIX);
public static final ConfigOptionList PANEL_POSITION = new ConfigOptionList("panelPosition", HudAlignment.TOP_LEFT);
public static final ConfigHotkey OPEN_CONFIG_GUI = new ConfigHotkey("openConfigGui", "M,U").apply(PREFIX);

	public static final List<IConfigBase> OPTIONS = List.of(BREAK_GUARD, PLACE_GUARD, PLACE_GUARD_EMPTY,
			HIGHLIGHT_MISSING_ITEM, SAFE_PICK_BLOCK, HIGHLIGHT_HELD_BLOCK, HIGHLIGHT_HELD_RANGE, BUILD_PROGRESS, LAYER_DONE_MESSAGE,
			LOW_MATERIAL_WARNING, LOW_MATERIAL_AMOUNT, CHEST_CONTENTS, PANEL_POSITION, OPEN_CONFIG_GUI);
	public static final List<IHotkey> HOTKEYS = List.of(BREAK_GUARD, PLACE_GUARD, HIGHLIGHT_HELD_BLOCK, BUILD_PROGRESS, OPEN_CONFIG_GUI);

	static {
		PANEL_POSITION.apply(PREFIX);
	}

	@Override
	public void load() {
		Path file = file();

		if (Files.isReadable(file)) {
			JsonElement element = JsonUtils.parseJsonFile(file);

			if (element != null && element.isJsonObject()) {
				ConfigUtils.readConfigBase(element.getAsJsonObject(), CATEGORY, OPTIONS);
			}
		}
	}

	@Override
	public void save() {
		JsonObject root = new JsonObject();
		ConfigUtils.writeConfigBase(root, CATEGORY, OPTIONS);
		JsonUtils.writeJsonToFile(root, file());
	}

	private static Path file() {
		return FileUtils.getConfigDirectory().resolve(LitematicaUtilsClient.MOD_ID + ".json");
	}
}
