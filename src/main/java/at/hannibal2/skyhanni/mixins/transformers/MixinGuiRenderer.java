package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.GuiRendererHook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public abstract class MixinGuiRenderer {

    @Inject(method = "draw", at = @At("HEAD"))
    private void uploadShapeData(CallbackInfo ci) {
        GuiRendererHook.INSTANCE.uploadShapeData();
    }

    @WrapOperation(
        method = "addElementToMesh",
        at = @At(
            value = "INVOKE",
            //? if >= 26.4 {
            target = "Lnet/minecraft/client/gui/GuiPipeline;pipeline()Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
            //? } elif 26.3 {
            /*target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;pipeline()Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;"*/
            //? } else {
            /*target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;pipeline()Lcom/mojang/blaze3d/pipeline/RenderPipeline;"*/
            //? }
        )
    )
    //~ if < 26.4 'GuiPipeline pipeline, Operation<RenderPipeline> original, @Local(argsOnly = true) GuiElementRenderState state' -> 'GuiElementRenderState state, Operation<RenderPipeline> original'
    private RenderPipeline replacePipeline(GuiPipeline pipeline, Operation<RenderPipeline> original, @Local(argsOnly = true) GuiElementRenderState state) {
        //~ if < 26.4 'state, pipeline,' -> 'state, state,'
        return GuiRendererHook.INSTANCE.replacePipeline(state, pipeline, original);
    }
}
