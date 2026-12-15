package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.KeyMappingHook;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class MixinKeyMapping {

    @Shadow
    private boolean isDown;

    @SuppressWarnings("FieldCanBeLocal")
    @Mutable
    @Shadow
    private int clickCount;

    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    public void noIsKeyDown(CallbackInfoReturnable<Boolean> cir) {
        @SuppressWarnings("DataFlowIssue")
        KeyMapping keyBinding = (KeyMapping) (Object) this;
        KeyMappingHook.INSTANCE.noIsKeyDown(cir, keyBinding, isDown);
    }

    @Inject(method = "consumeClick", at = @At("HEAD"), cancellable = true)
    public void noIsPressed(CallbackInfoReturnable<Boolean> cir) {
        @SuppressWarnings("DataFlowIssue")
        KeyMapping keyBinding = (KeyMapping) (Object) this;
        KeyMappingHook.INSTANCE.noIsPressed(cir, keyBinding, () -> this.clickCount = 0);
    }
}
