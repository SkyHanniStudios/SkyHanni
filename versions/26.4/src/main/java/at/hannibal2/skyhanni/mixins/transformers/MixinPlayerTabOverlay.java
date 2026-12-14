package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.api.minecraftevents.RenderEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public abstract class MixinPlayerTabOverlay {

    @Inject(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractContents(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
            shift = At.Shift.BEFORE
        ),
        cancellable = true
    )
    public void renderPlayerList(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postTablistLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }
}
