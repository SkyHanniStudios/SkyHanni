package at.hannibal2.skyhanni.mixins.transformers;

import at.hannibal2.skyhanni.mixins.hooks.EntityRenderStateStore;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class MixinEntityRenderState implements EntityRenderStateStore {
    @Unique
    Entity skyhanni$savedEntity = null;

    @Override
    public void skyhanni$setEntity(Entity entity) {
        skyhanni$savedEntity = entity;
    }

    @Override
    public Entity skyhanni$getEntity() {
        return skyhanni$savedEntity;
    }

    @Unique
    Integer skyhanni$alpha = null;

    @Override
    public void skyhanni$setAlpha(Integer alpha) {
        skyhanni$alpha = alpha;
    }

    @Override
    public Integer skyhanni$getAlpha() {
        return skyhanni$alpha;
    }

    //? if < 26.2 {
    /*@Unique
    boolean skyhanni$usingCustomOutline = false;

    @Override
    public void skyhanni$setUsingCustomOutline() {
        skyhanni$usingCustomOutline = true;
    }

    @Override
    public boolean skyhanni$isUsingCustomOutline() {
        return skyhanni$usingCustomOutline;
    }
    *///?}
}
