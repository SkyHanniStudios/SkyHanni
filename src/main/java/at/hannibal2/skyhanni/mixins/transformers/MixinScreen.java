package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.events.render.gui.ScreenDrawnEvent;
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class MixinScreen {

    @Inject(
        method = "extractRenderStateWithTooltipAndSubtitles",
        at = @At(
            value = "INVOKE",
            shift = At.Shift.AFTER,
            //~ if < 26.4 'GuiGraphicsExtractor;)V' -> 'GuiGraphicsExtractor;IIF)V'
            target = "Lnet/minecraft/client/gui/screens/Screen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
        )
    )
        //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, '
    private void wrapExtractBackground(GuiGraphicsExtractor context, CallbackInfo ci) {
        new ScreenDrawnEvent(context, MinecraftCompat.getScreen()).post();
    }
}
