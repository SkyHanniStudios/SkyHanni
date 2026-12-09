package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.ClientRegistriesHook;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.WritableRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenEntries.class)
public abstract class MixinDebugScreenEntries {

    @Inject(method = "bootstrap", at = @At("HEAD"))
    private static void bootstrap(WritableRegistry<DebugScreenEntry> registry, CallbackInfo ci) {
        ClientRegistriesHook.INSTANCE.registerSkyHanniDebugScreens(registry);
    }

}
