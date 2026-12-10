package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.features.chroma.ChromaFontManager;
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderLayers;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GlyphRenderTypes.class)
public abstract class MixinGlyphRenderTypes {

    @Unique
    private Identifier skyhanni$identifier;

    //~ if < 26.4 'createForGrayscaleTexture' -> 'createForIntensityTexture'
    @ModifyReturnValue(method = {"createForColorTexture", "createForGrayscaleTexture"}, at = @At("RETURN"))
    private static GlyphRenderTypes ofMethods(GlyphRenderTypes original, @Local(argsOnly = true, name = "name") Identifier identifier) {
        ((MixinGlyphRenderTypes) (Object) original).skyhanni$identifier = identifier;
        return original;
    }

    @Inject(method = "select", at = @At("HEAD"), cancellable = true)
    private void getRenderLayer(CallbackInfoReturnable<RenderType> cir) {
        if (ChromaFontManager.getGlyphIsChroma()) {
            cir.setReturnValue(SkyHanniRenderLayers.INSTANCE.getChromaTexturedWithIdentifier(skyhanni$identifier));
        }
    }
}
