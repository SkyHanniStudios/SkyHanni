package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.EntityTransparencyHook;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

// TODO Potentially rename to `SubmitNodeCollection`, after the 26.1 mixin is removed
@Mixin(SubmitNodeCollection.class)
public abstract class MixinSubmitNodeCollectionItem {

    @WrapMethod(method = "submitItem")
    private void submitTranslucentItem(
        PoseStack poseStack,
        ItemDisplayContext displayContext,
        int lightCoords,
        int overlayCoords,
        int outlineColor,
        int[] tintLayers,
        List<BakedQuad> quads,
        ItemStackRenderState.FoilType foilType,
        Operation<Void> original
    ) {
        original.call(
            poseStack, displayContext, lightCoords, overlayCoords, outlineColor,
            EntityTransparencyHook.itemTints(tintLayers), EntityTransparencyHook.itemQuads(quads, tintLayers.length), foilType
        );
    }
}
