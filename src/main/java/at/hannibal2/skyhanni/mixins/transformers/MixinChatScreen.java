package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.utils.chat.ChatClickActionManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import at.hannibal2.skyhanni.features.chat.CopyChat;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class MixinChatScreen {

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    public void mouseClicked(MouseButtonEvent click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() != InputConstants.MOUSE_BUTTON_RIGHT) return;
        CopyChat.handleCopyChat((int) click.x(), (int) click.y());
    }

    @WrapOperation(
        method = "mouseClicked",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/ChatScreen;handleComponentClicked(Lnet/minecraft/network/chat/Style;Z)Z"
        )
    )
    private boolean handleComponentClicked(
        ChatScreen instance,
        Style clicked,
        boolean allowInsertions,
        Operation<Boolean> original
    ) {
        if (allowInsertions && ChatClickActionManager.shouldBeClickable(clicked)) {
            return original.call(instance, clicked, false);
        }

        return original.call(instance, clicked, allowInsertions);
    }
}
