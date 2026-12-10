package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.api.minecraftevents.RenderEvents;
import at.hannibal2.skyhanni.data.ScoreboardData;
import at.hannibal2.skyhanni.events.TitleReceivedEvent;
import at.hannibal2.skyhanni.features.chat.ChatPeek;
import at.hannibal2.skyhanni.features.gui.customscoreboard.CustomScoreboard;
import at.hannibal2.skyhanni.utils.compat.TextCompatKt;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.Hud;

@Mixin(Hud.class)
public abstract class MixinHud {
    @Inject(method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/scores/Objective;)V", at = @At("HEAD"), cancellable = true)
    public void renderScoreboard(GuiGraphicsExtractor drawContext, Objective objective, CallbackInfo ci) {
        if (CustomScoreboard.isHideVanillaScoreboardEnabled()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker tickCounter, '
    public void renderHotbar(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postHotbarLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractItemHotbar", at = @At("TAIL"))
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker tickCounter, '
    public void renderHotbarTail(GuiGraphicsExtractor context, CallbackInfo ci) {
        RenderEvents.postHotbarLayerEventPost(context);
    }

    @Inject(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'GuiGraphicsExtractor;)' -> 'GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)'
            target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.BEFORE
        ),
        cancellable = true
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker tickCounter, '
    public void renderPlayerList(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postTablistLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(
        method = "extractHotbarAndDecorations",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'GuiGraphicsExtractor;)' -> 'GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)'
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.BEFORE
        ),
        cancellable = true
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker deltaTracker, '
    public void renderExperienceBar(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postExperienceBarLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(
        method = "extractHotbarAndDecorations",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'GuiGraphicsExtractor;)' -> 'GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)'
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            shift = At.Shift.AFTER
        )
    )
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker deltaTracker, '
    public void renderExperienceBarTail(GuiGraphicsExtractor context, CallbackInfo ci) {
        RenderEvents.postExperienceBarLayerEventPost(context);
    }

    @Inject(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V", shift = At.Shift.BEFORE), cancellable = true)
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker deltaTracker, '
    public void renderExperienceLevelHead(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postExperienceNumberLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V", shift = At.Shift.AFTER))
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker deltaTracker, '
    public void renderExperienceLevelTail(GuiGraphicsExtractor context, CallbackInfo ci) {
        RenderEvents.postExperienceNumberLayerEventPost(context);
    }

    @ModifyArg(
        method = "displayScoreboardSidebar",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"
        ),
        index = 1
    )
    private Component modifyScoreboardLine(Component str) {
        return ScoreboardData.tryToReplaceScoreboardLine(str);
    }

    @ModifyArg(
        method = "extractChat",
        at = @At(
            value = "INVOKE",
            //~ if < 26.4 'IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z' -> 'ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z'
            target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"
        ),
        //~ if < 26.4 '= 3' -> '= 5'
        index = 3
    )
    private ChatComponent.DisplayMode modifyRenderText(ChatComponent.DisplayMode mode) {
        if (ChatPeek.peek()) return ChatComponent.DisplayMode.FOREGROUND;
        return mode;
    }

    @WrapMethod(method = "setTitle")
    private void handleTitle(Component component, Operation<Void> original) {
        String formattedText = TextCompatKt.formattedTextCompat(component);
        if (!new TitleReceivedEvent(formattedText, false).post().isCancelled()) {
            original.call(component);
        }
    }

    @WrapMethod(method = "setSubtitle")
    private void handleSubtitle(Component component, Operation<Void> original) {
        String formattedText = TextCompatKt.formattedTextCompat(component);
        if (!new TitleReceivedEvent(formattedText, true).post().isCancelled()) {
            original.call(component);
        }
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    public void renderSelectedItemNamePre(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postHeldItemTooltipLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractSelectedItemName", at = @At("TAIL"))
    public void renderSelectedItemNamePost(GuiGraphicsExtractor context, CallbackInfo ci) {
        RenderEvents.postHeldItemTooltipLayerEventPost(context);
    }

    @Inject(method = "extractOverlayMessage", at = @At("HEAD"), cancellable = true)
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker deltaTracker, '
    public void renderOverlayMessagePre(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (RenderEvents.postActionBarLayerEventPre(context).isCancelled()) {
            ci.cancel();
        }
    }

    // RETURN rather than TAIL: the method returns early when there is no overlay message
    @Inject(method = "extractOverlayMessage", at = @At("RETURN"))
    //~ if < 26.4 'GuiGraphicsExtractor context, ' -> 'GuiGraphicsExtractor context, DeltaTracker deltaTracker, '
    public void renderOverlayMessagePost(GuiGraphicsExtractor context, CallbackInfo ci) {
        RenderEvents.postActionBarLayerEventPost(context);
    }
}
