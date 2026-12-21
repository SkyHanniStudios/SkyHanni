package at.hannibal2.skyhanni.mixins.hooks

import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef
import com.llamalad7.mixinextras.sugar.ref.LocalRef
import com.mojang.blaze3d.vertex.PoseStack
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey
import net.minecraft.client.renderer.Sheets
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.client.renderer.rendertype.LayeringTransform
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.resources.model.geometry.BakedQuad
import net.minecraft.client.resources.model.geometry.ItemQuads
import net.minecraft.util.ARGB
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemDisplayContext

//? if 26.3
import at.hannibal2.skyhanni.data.entity.EntityTransparencyManager

object EntityTransparencyHook {

    private const val MAIN_SAMPLER = "Sampler0"

    private val alphaKey = RenderStateDataKey.create<Int> { "skyhanni:entity_alpha" }
    private val currentAlpha get() = getEntityRenderState()?.getData(alphaKey)

    private class SkyHanniBakedItem {
        val tints: IntArray
        val quads: ItemQuads

        constructor(tints: IntArray, quads: ItemQuads) {
            this.tints = itemTints(tints)
            this.quads = itemQuads(quads, tints.size)
        }
    }

    private class SkyHanniBakedModel(renderType: RenderType, tint: Int) {
        val renderType: RenderType = modelRenderType(renderType)
        val tint: Int = applyAlpha(tint)
    }

    @JvmStatic
    fun extractAlpha(entity: Entity, state: EntityRenderState) {
        val alpha = (entity as? LivingEntity)?.let(EntityTransparencyManager::getAlpha)
        if (alpha != null || state.getData(alphaKey) != null) state.setData(alphaKey, alpha)
    }

    fun setAlpha(state: EntityRenderState, alpha: Int) = state.setData(alphaKey, alpha)

    private fun isTranslucent(): Boolean = currentAlpha != null

    private fun applyAlpha(argb: Int): Int = currentAlpha?.let { argb.withMaxAlpha(it) } ?: argb

    private fun modelRenderType(renderType: RenderType): RenderType {
        if (!isTranslucent() || renderType.hasBlending() || renderType.isOutline) return renderType
        val texture = renderType.state.textures[MAIN_SAMPLER]?.location() ?: return renderType
        if (renderType.state.layeringTransform == LayeringTransform.VIEW_OFFSET_Z_LAYERING) return RenderTypes.wolfArmorCracks(texture)
        //~ if 26.2 'entityTranslucentCull' -> 'entityTranslucentCullItemTarget'
        return RenderTypes.entityTranslucentCull(texture)
    }

    private fun itemTints(tints: IntArray): IntArray {
        val alpha = currentAlpha ?: return tints
        return IntArray(tints.size + 1) { (tints.getOrNull(it) ?: -1).withMaxAlpha(alpha) }
    }

    @JvmStatic
    private fun itemQuads(quads: ItemQuads, tintCount: Int): ItemQuads {
        if (!isTranslucent()) return quads
        //~if 26.2 'quads.all.map {' -> 'quads.map {'
        return quads.all.map { quad ->
            val info = quad.materialInfo()
            val tintIndex = info.tintIndex().takeIf { it in 0 until tintCount } ?: tintCount
            val material = BakedQuad.MaterialInfo(
                info.sprite(),
                info.layer(),
                info.itemRenderType().toTranslucent(),
                //? if >=26.3 {
                info.itemGlintRenderType().toTranslucent(),
                info.itemGlintSpecialRenderType().toTranslucent(),
                //? }
                tintIndex,
                //~if 26.2 'shadeDirectionOverride' -> 'shade'
                info.shadeDirectionOverride(),
                info.lightEmission(),
            )
            BakedQuad(
                quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                quad.direction(),
                material,
            )
        }.let {
            //~if 26.2 'ItemQuads.split(it)' -> 'it'
            ItemQuads.split(it)
        }
    }

    private fun RenderType.toTranslucent(): RenderType = when (this) {
        Sheets.cutoutItemSheet() -> Sheets.translucentItemSheet()
        Sheets.cutoutBlockItemSheet() -> Sheets.translucentBlockItemSheet()
        //? if >= 26.3 {
        Sheets.cutoutItemGlintSheet() -> Sheets.translucentItemGlintSheet()
        Sheets.cutoutBlockItemGlintSheet() -> Sheets.translucentBlockItemGlintSheet()
        Sheets.cutoutItemGlintSpecialSheet() -> Sheets.translucentItemGlintSpecialSheet()
        Sheets.cutoutBlockItemGlintSpecialSheet() -> Sheets.translucentBlockItemGlintSpecialSheet()
        //?}
        else -> this
    }

    private fun Int.withMaxAlpha(alpha: Int) = ARGB.color(minOf(ARGB.alpha(this), alpha), this)

    fun onSubmitModel(renderType: LocalRef<RenderType>, tintedColor: LocalIntRef) {
        val baked = SkyHanniBakedModel(renderType.get(), tintedColor.get())
        renderType.set(baked.renderType)
        tintedColor.set(baked.tint)
    }

    fun onSubmitItem(
        // Required for Java interop with Operation<Void>
        @Suppress("ForbiddenVoid")
        original: Operation<Void>,
        quads: ItemQuads,
        tintLayers: IntArray,
        poseStack: PoseStack,
        displayContext: ItemDisplayContext,
        lightCoords: Int,
        overlayCoords: Int,
        outlineColor: Int,
        foilType: ItemStackRenderState.FoilType,
    ) {
        val baked = SkyHanniBakedItem(tintLayers, quads)
        original.call(poseStack, displayContext, lightCoords, overlayCoords, outlineColor, baked.tints, baked.quads, foilType)
    }
}
