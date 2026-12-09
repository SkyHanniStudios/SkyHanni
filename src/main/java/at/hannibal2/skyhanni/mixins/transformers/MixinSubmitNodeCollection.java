package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.EntityTransparencyHook;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.item.ItemStackRenderState;
//?if >=26.3
import net.minecraft.client.resources.model.geometry.ItemQuads;
//?if 26.2 {
/*import net.minecraft.client.resources.model.geometry.BakedQuad;
import java.util.List;*/
//? }
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SubmitNodeCollection.class)
public abstract class MixinSubmitNodeCollection {

    @WrapMethod(method = "submitItem")
    private void submitTranslucentItem(
        PoseStack poseStack,
        ItemDisplayContext displayContext,
        int lightCoords,
        int overlayCoords,
        int outlineColor,
        int[] tintLayers,
        //~if 26.2 'ItemQuads' -> 'List<BakedQuad>'
        ItemQuads quads,
        ItemStackRenderState.FoilType foilType,
        Operation<Void> original
    ) {
        EntityTransparencyHook.SkyHanniBakedItem baked = new EntityTransparencyHook.SkyHanniBakedItem(tintLayers, quads);
        original.call(poseStack, displayContext, lightCoords, overlayCoords, outlineColor, baked.getTints(), baked.getQuads(), foilType);
    }
}
