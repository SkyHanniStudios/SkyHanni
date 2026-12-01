package at.hannibal2.skyhanni.mixins.transformers.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "tech.thatgravyboat.repolib.api.recipes.ShopRecipe")
public interface RepoLibShopRecipeAccessor {
    @Accessor("npc")
    String npc();
}
