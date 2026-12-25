package dev.ssrodri.litematicautils.gametest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;

/** Every digging, arm swing, use and inventory packet the client sends. */
public final class PacketLog {
	private static final List<String> PACKETS = new ArrayList<>();

	private PacketLog() {
	}

	public static synchronized void add(Packet<?> packet) {
		if (packet instanceof ServerboundPlayerActionPacket action) {
			PACKETS.add(action.getAction() + " " + action.getPos().toShortString());
		} else if (packet instanceof ServerboundUseItemOnPacket || packet instanceof ServerboundUseItemPacket) {
			PACKETS.add("USE");
		} else if (packet instanceof ServerboundSetCarriedItemPacket carried) {
			PACKETS.add("SLOT " + carried.getSlot());
		} else if (packet instanceof ServerboundContainerClickPacket) {
			PACKETS.add("CONTAINER_CLICK");
		} else if (packet instanceof ServerboundSetCreativeModeSlotPacket) {
			PACKETS.add("CREATIVE_SLOT");
		} else if (packet instanceof ServerboundPickItemFromBlockPacket) {
			PACKETS.add("PICK");
		} else if (packet instanceof ServerboundSwingPacket) {
			PACKETS.add("SWING");
		}
	}

	static synchronized List<String> drain() {
		List<String> packets = List.copyOf(PACKETS);
		PACKETS.clear();
		return packets;
	}
}
