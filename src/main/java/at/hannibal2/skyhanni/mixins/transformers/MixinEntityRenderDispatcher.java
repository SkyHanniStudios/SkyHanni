package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.data.EntityData;
import at.hannibal2.skyhanni.mixins.hooks.EntityRenderDispatcherHookKt;
import at.hannibal2.skyhanni.mixins.hooks.EntityRenderStateHook;
import at.hannibal2.skyhanni.mixins.hooks.EntityTransparencyHook;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRenderDispatcher<E extends Entity, S extends EntityRenderState> {
    @Inject(method = "submit", at = @At(value = "HEAD"))
    public void onRenderPre(EntityRenderState renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CallbackInfo ci) {
        EntityRenderDispatcherHookKt.setEntity(renderState);
    }

    @Inject(method = "submit", at = @At(value = "RETURN"))
    public void onRenderPost(EntityRenderState renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CallbackInfo ci) {
        EntityRenderDispatcherHookKt.clearEntity();
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void onExtractEntity(Entity entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderStateHook.onExtractRenderState(entity, cir.getReturnValue());
    }

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void shouldRender(
        Entity entity,
        Frustum culler,
        double camX,
        double camY,
        double camZ,
        //? if >= 26.3
        float partialTicks,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (!EntityData.shouldRender(entity, camX, camY, camZ)) {
            cir.setReturnValue(false);
        }
    }
}
