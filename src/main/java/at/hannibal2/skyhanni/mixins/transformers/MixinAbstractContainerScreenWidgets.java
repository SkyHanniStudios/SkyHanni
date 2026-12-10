package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.data.GlobalRender;
import at.hannibal2.skyhanni.data.GuiData;
import at.hannibal2.skyhanni.data.ToolTipData;
import at.hannibal2.skyhanni.data.model.TextInput;
import at.hannibal2.skyhanni.events.GuiContainerEvent;
import at.hannibal2.skyhanni.events.GuiKeyPressEvent;
import at.hannibal2.skyhanni.events.render.gui.DrawBackgroundEvent;
import at.hannibal2.skyhanni.features.inventory.BetterContainers;
import at.hannibal2.skyhanni.features.inventory.MiddleClickFix;
import at.hannibal2.skyhanni.mixins.hooks.GuiContainerHook;
import at.hannibal2.skyhanni.mixins.hooks.SlotWidgetHook;
import at.hannibal2.skyhanni.utils.DelayedRun;
import at.hannibal2.skyhanni.utils.InputKeys;
import at.hannibal2.skyhanni.utils.KeyboardManager;
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreenWidgets extends Screen {
    @Shadow
    public int leftPos;

    @Shadow
    public int topPos;

    @Shadow
    @Nullable
    public abstract SlotWidget getHoveredSlot();

    @Unique
    private final GuiContainerHook skyhanni$hook = new GuiContainerHook(this);

    protected MixinAbstractContainerScreenWidgets(Component title) {
        super(title);
    }

    @Inject(method = "extractRenderState", at = @At(value = "HEAD"), cancellable = true)
    private void renderHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (GlobalRender.getRenderDisabled()) return;
        AbstractContainerScreen<?> gui = (AbstractContainerScreen<?>) (Object) this;
        if (new GuiContainerEvent.PreDraw(graphics, gui, gui.getMenu(), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks()).post().isCancelled()) {
            GuiData.setPreDrawEventCancelled(true);
            ci.cancel();
        } else {
            DelayedRun.runNextTick(() -> GuiData.setPreDrawEventCancelled(false));
        }
    }

    @Inject(method = "extractRenderState", at = @At(value = "TAIL"), cancellable = true)
    private void renderTail(GuiGraphicsExtractor context, CallbackInfo ci) {
        skyhanni$hook.onDrawScreenAfter(context, context.mouseX(), context.mouseY(), ci);
    }

    @Inject(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", shift = At.Shift.AFTER))
    private void renderBackgroundTexture(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (MinecraftCompat.getLocalWorldExists() && MinecraftCompat.getLocalPlayerExists()) {
            new DrawBackgroundEvent(context).post();
        }
    }

    @Inject(method = "keyPressed", at = @At(value = "HEAD"), cancellable = true)
    private void keyPressed(KeyEvent input, CallbackInfoReturnable<Boolean> cir) {
        TextInput.onGuiInput(cir);
        var key = InputKeys.keyEvent(input);
        boolean shouldCancelInventoryClose = KeyboardManager.checkIsInventoryClosure(key);
        if (new GuiKeyPressEvent.GuiKeyboardKeyPressEvent((AbstractContainerScreen<?>) (Object) this).post().isCancelled() || shouldCancelInventoryClose) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mouseClicked", at = @At(value = "HEAD"), cancellable = true)
    private void mouseClicked(MouseButtonEvent mouseButtonEvent, boolean bl, CallbackInfoReturnable<Boolean> cir) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
        if (new GuiKeyPressEvent.GuiMouseButtonPressEvent(screen).post().isCancelled()) {
            cir.setReturnValue(false);
        }
    }

    @ModifyArg(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"), index = 4)
    private int customForegroundTextColor(int colour) {
        return BetterContainers.getTextColor(colour);
    }

    @ModifyExpressionValue(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasInfiniteMaterials()Z"))
    private boolean fixMiddleClick(boolean original) {
        if (!MiddleClickFix.INSTANCE.isEnabled()) return original;
        return true;
    }

    @Inject(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;onClose()V", shift = At.Shift.BEFORE), cancellable = true)
    private void closeWindowPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        skyhanni$hook.closeWindowPressed(cir);
    }

    @Inject(
        method = "extractContents",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlots(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
        )
    )
    private void backgroundDrawn(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        SlotWidget hovered = getHoveredSlot();
        ToolTipData.INSTANCE.setLastSlot(hovered == null ? null : hovered.slot());
        SlotWidgetHook.withContainerOffset(graphics, leftPos, topPos, () ->
            skyhanni$hook.backgroundDrawn(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks())
        );
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void preDraw(GuiGraphicsExtractor context, CallbackInfo ci) {
        skyhanni$hook.preDraw(context, context.mouseX(), context.mouseY(), context.partialTicks(), ci);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void postDraw(GuiGraphicsExtractor context, CallbackInfo ci) {
        skyhanni$hook.postDraw(context, context.mouseX(), context.mouseY(), context.partialTicks());
    }

    @Inject(
        method = "extractContents",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlots(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onForegroundDraw(GuiGraphicsExtractor context, CallbackInfo ci) {
        SlotWidgetHook.withContainerOffset(context, leftPos, topPos, () ->
            skyhanni$hook.foregroundDrawn(context, context.mouseX(), context.mouseY(), context.partialTicks())
        );
    }

    @WrapMethod(
        method = "slotClicked(Lnet/minecraft/client/gui/components/inventory/SlotWidget;IILnet/minecraft/world/inventory/ContainerInput;)V"
    )
    private void onMouseClick(SlotWidget slot, int slotId, int buttonNum, ContainerInput containerInput, Operation<Void> original) {
        SlotWidgetHook.onMouseClick(this, original, slot, slotId, buttonNum, containerInput);
    }
}
