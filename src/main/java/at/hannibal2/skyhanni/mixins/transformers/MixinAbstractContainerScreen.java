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
//? if >= 26.4
import at.hannibal2.skyhanni.mixins.hooks.SlotWidgetHook;
import at.hannibal2.skyhanni.utils.DelayedRun;
import at.hannibal2.skyhanni.utils.InputKeys;
import at.hannibal2.skyhanni.utils.KeyboardManager;
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//? if < 26.4 {
//import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//import com.llamalad7.mixinextras.sugar.Local;
//? }
//? if >= 26.4
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
//? if < 26.4 {
//import net.minecraft.world.inventory.Slot;
//import net.minecraft.world.item.ItemStack;
//? }
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if < 26.4
//import java.util.List;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreen extends Screen {
    //? if < 26.4 {
    /*@Shadow
    @Nullable
    protected Slot hoveredSlot;*/
    //? } else {
    @Shadow
    public int leftPos;
    @Shadow
    public int topPos;
    @Shadow
    @Nullable
    public abstract SlotWidget getHoveredSlot();
    //? }

    @Unique
    private final GuiContainerHook skyhanni$hook = new GuiContainerHook(this);

    protected MixinAbstractContainerScreen(Component title) {
        super(title);
    }

    @Inject(method = "extractRenderState", at = @At(value = "HEAD"), cancellable = true)
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks,'
    private void renderHead(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (GlobalRender.getRenderDisabled()) return;
        AbstractContainerScreen<?> gui = (AbstractContainerScreen<?>) (Object) this;
        //? if < 26.4
        //if (new GuiContainerEvent.PreDraw(context, gui, gui.getMenu(), mouseX, mouseY, deltaTicks).post().isCancelled()) {
        //? else
        if (new GuiContainerEvent.PreDraw(context, gui, gui.getMenu(), context.mouseX(), context.mouseY(), context.partialTicks()).post().isCancelled()) {
            GuiData.setPreDrawEventCancelled(true);
            ci.cancel();
        } else {
            DelayedRun.runNextTick(() -> GuiData.setPreDrawEventCancelled(false));
        }
    }

    @Inject(method = "extractRenderState", at = @At(value = "TAIL"), cancellable = true)
        //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks,'
    private void renderTail(GuiGraphicsExtractor context, CallbackInfo ci) {
        //~ if < 26.4 'context, context.mouseX(), context.mouseY(),' -> 'context, mouseX, mouseY,'
        skyhanni$hook.onDrawScreenAfter(context, context.mouseX(), context.mouseY(), ci);
    }

    @Inject(
        method = "extractContents",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'GuiGraphicsExtractor;)V' -> 'GuiGraphicsExtractor;IIF)V'
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.AFTER
        )
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, '
    private void renderBackgroundTexture(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (MinecraftCompat.getLocalWorldExists() && MinecraftCompat.getLocalPlayerExists()) {
            new DrawBackgroundEvent(context).post();
        }
    }

    //? if < 26.4 {
    /*@ModifyArg(
        method = "extractTooltip",
        at = @At(
            value = "INVOKE",
            //~ if 26.2 'Z)' -> ')'
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;IILnet/minecraft/resources/Identifier;Z)V"
        ),
        index = 1
    )
    private List<Component> renderBackground(List<Component> textTooltip, @Local ItemStack itemStack, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
        return ToolTipData.processModernTooltip(graphics, itemStack, textTooltip);
    }*/
    //? }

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

    //? if < 26.4 {
    /*@WrapOperation(
        method = "extractSlotHighlightBack",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;isHighlightable()Z")
    )
    private boolean canBeHighlightedBack(Slot slot, Operation<Boolean> original) {
        return BetterContainers.slotCanBeHighlighted(slot, original.call(slot));
    }

    @WrapOperation(
        method = "extractSlotHighlightFront",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;isHighlightable()Z")
    )
    private boolean canBeHighlightedFront(Slot slot, Operation<Boolean> original) {
        return BetterContainers.slotCanBeHighlighted(slot, original.call(slot));
    }*/
    //? }

    @ModifyExpressionValue(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasInfiniteMaterials()Z"))
    private boolean fixMiddleClick(boolean original) {
        if (!MiddleClickFix.INSTANCE.isEnabled()) return original;
        return true;
    }

    @Inject(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;onClose()V", shift = At.Shift.BEFORE), cancellable = true)
    private void closeWindowPressed(KeyEvent input, CallbackInfoReturnable<Boolean> cir) {
        skyhanni$hook.closeWindowPressed(cir);
    }

    @Inject(
        method = "extractContents",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'extractSlots' -> 'extractSlotHighlightBack'
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlots(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
        )
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, '
    private void backgroundDrawn(GuiGraphicsExtractor context, CallbackInfo ci) {
        //? if < 26.4 {
        //skyhanni$hook.backgroundDrawn(context, mouseX, mouseY, deltaTicks);
        //? } else {
        SlotWidget hovered = getHoveredSlot();
        ToolTipData.INSTANCE.setLastSlot(hovered == null ? null : hovered.slot());
        SlotWidgetHook.withContainerOffset(context, leftPos, topPos, () ->
            skyhanni$hook.backgroundDrawn(context, context.mouseX(), context.mouseY(), context.partialTicks())
        );
        //? }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, '
    private void preDraw(GuiGraphicsExtractor context, CallbackInfo ci) {
        //? if < 26.4
        //skyhanni$hook.preDraw(context, mouseX, mouseY, deltaTicks, ci);
        //? else
        skyhanni$hook.preDraw(context, context.mouseX(), context.mouseY(), context.partialTicks(), ci);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, '
    private void postDraw(GuiGraphicsExtractor context, CallbackInfo ci) {
        //? if < 26.4
        //skyhanni$hook.postDraw(context, mouseX, mouseY, deltaTicks);
        //? else
        skyhanni$hook.postDraw(context, context.mouseX(), context.mouseY(), context.partialTicks());
    }

    @Inject(
        method = "extractContents",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'extractSlots' -> 'extractSlotHighlightFront'
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlots(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.AFTER
        )
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, '
    private void onForegroundDraw(GuiGraphicsExtractor context, CallbackInfo ci) {
        //? if < 26.4 {
        /*skyhanni$hook.foregroundDrawn(context, mouseX, mouseY, deltaTicks);*/
        //? } else {
        SlotWidgetHook.withContainerOffset(context, leftPos, topPos, () ->
            skyhanni$hook.foregroundDrawn(context, context.mouseX(), context.mouseY(), context.partialTicks())
        );
        //? }
    }

    //? if < 26.4 {
    /*@Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
    private void onDrawSlot(GuiGraphicsExtractor guiGraphics, Slot slot, int i, int j, CallbackInfo ci) {
        skyhanni$hook.onDrawSlot(slot, ci);
    }

    @Inject(method = "extractSlot", at = @At("RETURN"))
    private void onDrawSlotReturn(GuiGraphicsExtractor guiGraphics, Slot slot, int i, int j, CallbackInfo ci) {
        skyhanni$hook.onDrawSlotPost(slot);
    }*/
    //? }

    //~ if < 26.4 'slotClicked' -> 'slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V'
    @WrapMethod(method = "slotClicked")
    //~ if < 26.4 'SlotWidget slotWidget' -> 'Slot slot'
    private void onMouseClick(SlotWidget slotWidget, int slotId, int buttonNum, ContainerInput containerInput, Operation<Void> original) {
        //? if < 26.4 {
        /*skyhanni$hook.onMouseClick(original, slot, slotId, buttonNum, containerInput);*/
        //? } else {
        SlotWidgetHook.onMouseClick(this, original, slotWidget, slotId, buttonNum, containerInput);
        //? }
    }

    //? if < 26.4 {
    /*@Inject(
        method = "extractContents",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlotHighlightBack(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void renderTooltipBackgroundTexture(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        ToolTipData.INSTANCE.setLastSlot(this.hoveredSlot);
    }*/
    //? }
}
