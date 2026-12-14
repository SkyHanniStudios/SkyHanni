package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.features.inventory.BetterContainers;
import at.hannibal2.skyhanni.mixins.hooks.SlotWidgetHook;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotWidget.class)
public abstract class MixinSlotWidget extends AbstractWidget {
    @Shadow
    @Final
    protected static Identifier SLOT_HIGHLIGHT_BACK_SPRITE;

    @Shadow
    @Final
    protected static Identifier SLOT_HIGHLIGHT_FRONT_SPRITE;

    @Shadow
    @Final
    private Slot slot;

    protected MixinSlotWidget(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Shadow
    protected abstract void extractSlotHighlight(GuiGraphicsExtractor graphics, Identifier sprite);

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void onDrawSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!SlotWidgetHook.onDrawSlot(graphics, slot, getX() + 1, getY() + 1)) return;
        extractSlotHighlight(graphics, SLOT_HIGHLIGHT_BACK_SPRITE);
        extractSlotHighlight(graphics, SLOT_HIGHLIGHT_FRONT_SPRITE);
        ci.cancel();
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void onDrawSlotReturn(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        SlotWidgetHook.onDrawSlotPost(graphics, slot, getX() + 1, getY() + 1);
    }

    @WrapOperation(
        method = "extractSlotHighlight",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;isHighlightable()Z")
    )
    private boolean canBeHighlighted(Slot slot, Operation<Boolean> original) {
        return BetterContainers.slotCanBeHighlighted(slot, original.call(slot));
    }

    @WrapMethod(method = "extractTooltipForNextRenderPass")
    private void trackTooltipGraphics(GuiGraphicsExtractor graphics, Operation<Void> original) {
        SlotWidgetHook.withTooltipGraphics(graphics, () -> original.call(graphics));
    }
}
