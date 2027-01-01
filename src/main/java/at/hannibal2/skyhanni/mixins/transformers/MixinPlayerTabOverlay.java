package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.GuiPlayerTabOverlayHookKt;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerTabOverlay.class)
public abstract class MixinPlayerTabOverlay {

    @ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
    private Component modifyNameForDisplay(Component original) {
        return GuiPlayerTabOverlayHookKt.getPlayerName(original);
    }
}
