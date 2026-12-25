package dev.ssrodri.litematicautils.gametest.mixin;

import dev.ssrodri.litematicautils.gametest.PacketLog;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ClientCommonPacketListenerImplMixin {
	@Inject(method = "send", at = @At("HEAD"))
	private void record(Packet<?> packet, CallbackInfo ci) {
		PacketLog.add(packet);
	}
}
