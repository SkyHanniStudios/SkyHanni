package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.EntityTransparencyHook;
import at.hannibal2.skyhanni.mixins.hooks.HideArmorHook;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//?if 26.2
//import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
//?if >=26.3
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

//?if 26.2
//import net.minecraft.client.renderer.feature.ModelFeatureRenderer;

@Mixin(CapeLayer.class)
public abstract class MixinCapeLayer {
    // Vanilla shifts the cape onto the chestplate to stop it from clipping. With the chestplate hidden,
    // that offset leaves the cape floating, so it is skipped to put the cape back onto the shoulders.
    @WrapWithCondition(
        method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V")
    )
    private boolean wrapChestplateCapeOffset(PoseStack instance, float xo, float yo, float zo) {
        return !HideArmorHook.shouldHideSlot(EquipmentSlot.CHEST);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(
        method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
        at = @At(
            value = "INVOKE",
            //~if 26.2  'RenderType;III' -> 'RenderType;IIILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;'
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;III)V"
        )
    )
    private void submitTranslucentCape(
        //~if 26.2 'int k,' -> 'int k, ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,'
        //~if 26.2 'Operation<Void> original' -> 'Operation<Void> original, @Local(name = "skin") PlayerSkin skin'
        SubmitNodeCollector instance, Model model, Object o, PoseStack poseStack, RenderType renderType, int i, int j, int k, Operation<Void> original
    ) {
        //?if >= 26.3
        PlayerSkin skin = ((AvatarRenderState)o).skin;
        //~if 26.2 'i, j, k,' -> 'i, j, k, crumblingOverlay,'
        EntityTransparencyHook.submitTranslucentCape(instance, model, o, poseStack, renderType, i, j, k, original, skin);
    }
}
