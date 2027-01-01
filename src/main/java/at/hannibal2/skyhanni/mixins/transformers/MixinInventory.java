package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.HeldItemHook;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Inventory.class)
public abstract class MixinInventory {

    @WrapMethod(method = "setItem")
    public void setItem(int slot, ItemStack newStack, Operation<Void> original) {
        original.call(slot, newStack);
        HeldItemHook.onSetItem((Inventory) (Object) this);
    }

    @WrapMethod(method = "setSelectedSlot")
    public void setSelectedSlot(int newSlot, Operation<Void> original) {
        original.call(newSlot);
        HeldItemHook.check((Inventory) (Object) this);
    }
}
