package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.features.garden.farming.GardenCustomKeybinds
import at.hannibal2.skyhanni.test.graph.GraphEditor
import net.minecraft.client.KeyMapping
import net.minecraft.client.ToggleKeyMapping
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable

object KeyMappingHook {

    fun noIsKeyDown(cir: CallbackInfoReturnable<Boolean>, keyBinding: KeyMapping, isDown: Boolean) {
        GardenCustomKeybinds.isKeyDown(keyBinding, isDown, cir)
        if (keyBinding is ToggleKeyMapping && keyBinding.needsToggle.asBoolean) return
        if (TextInput.onMinecraftInput() || GraphEditor.onMinecraftInput(keyBinding)) {
            cir.returnValue = false
        }
    }

    fun noIsPressed(cir: CallbackInfoReturnable<Boolean>, keyBinding: KeyMapping, resetClickCount: Runnable) {
        GardenCustomKeybinds.isKeyPressed(keyBinding, cir)
        if (cir.isCancelled) resetClickCount.run()
        if (keyBinding is ToggleKeyMapping && keyBinding.needsToggle.asBoolean) return
        if (TextInput.onMinecraftInput() || GraphEditor.onMinecraftInput(keyBinding)) {
            cir.returnValue = false
        }
    }
}
