package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.EntityPortraitWidgetHook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityPortraitWidget.class)
public abstract class MixinEntityPortraitWidget {

    @WrapOperation(
        method = "extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIFFFLnet/minecraft/client/renderer/entity/state/EntityRenderState;)V",
        at = @At(value = "INVOKE", target = "Ljava/lang/Math;atan(D)D", ordinal = 0)
    )
    private static double useCustomMouseX(
        double value,
        Operation<Double> original,
        @Local(argsOnly = true) GuiGraphicsExtractor graphics,
        @Local(argsOnly = true, ordinal = 2) float rotationScale
    ) {
        return original.call(EntityPortraitWidgetHook.adjustX(value, graphics.mouseX(), rotationScale));
    }

    @WrapOperation(
        method = "extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIFFFLnet/minecraft/client/renderer/entity/state/EntityRenderState;)V",
        at = @At(value = "INVOKE", target = "Ljava/lang/Math;atan(D)D", ordinal = 1)
    )
    private static double useCustomMouseY(
        double value,
        Operation<Double> original,
        @Local(argsOnly = true) GuiGraphicsExtractor graphics,
        @Local(argsOnly = true, ordinal = 2) float rotationScale
    ) {
        return original.call(EntityPortraitWidgetHook.adjustY(value, graphics.mouseY(), rotationScale));
    }
}
