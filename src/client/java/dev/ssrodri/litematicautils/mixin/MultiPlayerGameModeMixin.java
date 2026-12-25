package dev.ssrodri.litematicautils.mixin;

import dev.ssrodri.litematicautils.ChestMemory;
import dev.ssrodri.litematicautils.Configs;
import dev.ssrodri.litematicautils.PlacementCheck;
import dev.ssrodri.litematicautils.SchematicMatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The entry points for breaking blocks, on the first click and on every tick after it, and for placing them. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	public abstract void stopDestroyBlock();

	@Inject(method = {"startDestroyBlock", "continueDestroyBlock"}, at = @At("HEAD"), cancellable = true)
	private void litematicaUtils$protect(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		if (Configs.BREAK_GUARD.getBooleanValue() && this.minecraft.level != null
				&& SchematicMatcher.matches(pos, this.minecraft.level.getBlockState(pos))) {
			// Drops the progress on the previous block when the crosshair moves onto a protected one.
			this.stopDestroyBlock();
			cir.setReturnValue(false);
		}
	}

	/** Stops the click before anything is sent, so that the server never sees it. */
	@Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
	private void litematicaUtils$checkPlacement(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
			CallbackInfoReturnable<InteractionResult> cir) {
		if (Configs.PLACE_GUARD.getBooleanValue()) {
			Component problem = PlacementCheck.problem(player, hand, hit);

			if (problem != null) {
				this.minecraft.gui.hud.setOverlayMessage(problem, false);
				cir.setReturnValue(InteractionResult.FAIL);
				return;
			}
		}

		ChestMemory.onClick(this.minecraft, hit.getBlockPos());
	}
}
