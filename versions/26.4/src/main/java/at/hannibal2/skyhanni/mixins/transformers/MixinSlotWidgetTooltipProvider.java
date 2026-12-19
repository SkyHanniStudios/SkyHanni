package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.SlotWidgetHook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;

@Mixin(SlotWidget.TooltipProvider.WithDefaultFilledSlot.class)
public abstract class MixinSlotWidgetTooltipProvider {

    @WrapOperation(
        method = "forFilledSlot",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/Tooltip;createForItem(Ljava/util/List;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/gui/components/Tooltip;"
        )
    )
    private Tooltip processTooltip(List<Component> lines, ItemStack stack, Operation<Tooltip> original) {
        return SlotWidgetHook.createTooltip(lines, stack, original);
    }
}
