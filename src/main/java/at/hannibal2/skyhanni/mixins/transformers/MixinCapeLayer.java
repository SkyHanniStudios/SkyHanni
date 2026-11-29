package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.EntityTransparencyHook;
import at.hannibal2.skyhanni.mixins.hooks.HideArmorHookKt;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CapeLayer.class)
public abstract class MixinCapeLayer {

    // Vanilla shifts the cape onto the chestplate to stop it from clipping. With the chestplate hidden,
    // that offset leaves the cape floating, so it is skipped to put the cape back onto the shoulders.
    @WrapWithCondition(
        method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V")
    )
    private boolean wrapChestplateCapeOffset(PoseStack instance, float x, float y, float z) {
        return !HideArmorHookKt.shouldHideSlot(EquipmentSlot.CHEST);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void submitTranslucentCape(
        SubmitNodeCollector collector,
        Model model,
        Object state,
        PoseStack poseStack,
        RenderType renderType,
        int lightCoords,
        int overlayCoords,
        int outlineColor,
        ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
        Operation<Void> original,
        @Local(name = "skin") PlayerSkin skin
    ) {
        if (!EntityTransparencyHook.isTranslucent()) {
            original.call(collector, model, state, poseStack, renderType, lightCoords, overlayCoords, outlineColor, crumblingOverlay);
            return;
        }
        if (skin == null || skin.cape() == null) return;

        RenderType translucent = RenderTypes.entityTranslucentCullItemTarget(skin.cape().texturePath());
        collector.submitModel(model, state, poseStack, translucent, lightCoords, overlayCoords, EntityTransparencyHook.applyAlpha(-1), null, outlineColor, crumblingOverlay);
    }
}
