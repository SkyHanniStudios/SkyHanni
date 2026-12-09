package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.entity.EntityTransparencyManager
import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import com.mojang.blaze3d.vertex.PoseStack
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey
import net.minecraft.client.model.Model
import net.minecraft.client.renderer.Sheets
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.entity.state.EntityRenderState
//?if 26.2
//import net.minecraft.client.renderer.feature.ModelFeatureRenderer
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.resources.model.geometry.BakedQuad
//? if >=26.3
import net.minecraft.client.resources.model.geometry.ItemQuads
import net.minecraft.util.ARGB
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.PlayerSkin

object EntityTransparencyHook {

    private val alphaKey = RenderStateDataKey.create<Int> { "skyhanni:entity_alpha" }
    private val currentAlpha get() = getEntityRenderState()?.getData(alphaKey)

    class SkyHanniBakedItem {
        val tints: IntArray
        val quads: ItemQuads

        constructor(tints: IntArray, quads: ItemQuads) {
            this.tints = itemTints(tints)
            this.quads = itemQuads(quads, this.tints.size)
        }
    }

    @JvmStatic
    fun extract(entity: Entity, state: EntityRenderState) {
        val alpha = (entity as? LivingEntity)?.let(EntityTransparencyManager::getAlpha)
        if (alpha != null || state.getData(alphaKey) != null) state.setData(alphaKey, alpha)
    }

    fun setAlpha(state: EntityRenderState, alpha: Int) = state.setData(alphaKey, alpha)

    @JvmStatic
    fun isTranslucent(): Boolean = currentAlpha != null

    @JvmStatic
    fun applyAlpha(argb: Int): Int = currentAlpha?.let { argb.withMaxAlpha(it) } ?: argb

    @JvmStatic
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

    @JvmStatic
    @Suppress("ForbiddenVoid")
    fun <S : Any> submitTranslucentCape(
        collector: SubmitNodeCollector,
        model: Model<in S>,
        state: S,
        poseStack: PoseStack,
        renderType: RenderType?,
        lightCoords: Int,
        overlayCoords: Int,
        outlineColor: Int,
        //?if 26.2
        //crumblingOverlay: ModelFeatureRenderer.CrumblingOverlay?,
        original: Operation<Void?>,
        skin: PlayerSkin,
    ) {
        if (!isTranslucent()) {
            //~if 26.2 ', outlineColor)' -> ', outlineColor, crumblingOverlay)'
            original.call(collector, model, state, poseStack, renderType, lightCoords, overlayCoords, outlineColor)
            return
        }
        val cape = skin.cape() ?: return

        //~ if 26.2 'entityTranslucentCull' -> 'entityTranslucentCullItemTarget'
        val translucentType = RenderTypes.entityTranslucentCull(cape.texturePath())
        collector.submitModel(
            model,
            state,
            poseStack,
            translucentType,
            lightCoords,
            overlayCoords,
            applyAlpha(-1),
            null,
            outlineColor,
            //?if 26.2
            //crumblingOverlay,
        )
    }
}
