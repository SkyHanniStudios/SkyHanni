package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.events.render.gui.ScreenDrawnEvent;
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Screen.class)
public abstract class MixinScreen {

    @WrapOperation(
        method = "extractRenderStateWithTooltipAndSubtitles",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'GuiGraphicsExtractor;)V' -> 'GuiGraphicsExtractor;IIF)V'
            target = "Lnet/minecraft/client/gui/screens/Screen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
        )
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, Operation<Void> original' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, Operation<Void> original'
    private void wrapExtractBackground(Screen instance, GuiGraphicsExtractor context, Operation<Void> original) {
        //~ if < 26.4 '(instance, context)' -> '(instance, context, mouseX, mouseY, deltaTicks)'
        original.call(instance, context);
        new ScreenDrawnEvent(context, MinecraftCompat.getScreen()).post();
    }
}
