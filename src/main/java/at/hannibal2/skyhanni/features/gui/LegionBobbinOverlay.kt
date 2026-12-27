package at.hannibal2.skyhanni.features.gui

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemsJson
import at.hannibal2.skyhanni.data.mob.MobFilter.isRealPlayer
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHypixelEnchantments
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemUuid
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import at.hannibal2.skyhanni.utils.compat.append
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.bold
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.toRenderables
import net.minecraft.ChatFormatting
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.FishingHook
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object LegionBobbinOverlay {

    private val config get() = SkyHanniMod.feature.gui.legionBobbinOverlay

    private var bobbersDistance = 30.0
    private var bobbersLimit = 5
    private var bobbersMult = 0.2

    private var legionDistance = 30.0
    private var legionLimit = 20
    private var legionMult = 0.07

    @Suppress("VarCouldBeVal")
    private var nearbyBobbers: Int = 0

    @Suppress("VarCouldBeVal")
    private var nearbyPlayers: Int = 0

    @Suppress("VarCouldBeVal")
    private var armorLegionBuff: Double = 0.0

    @Suppress("VarCouldBeVal")
    private var armorBobbinBuff: Double = 0.0

    private val wearingLegion: Boolean get() = armorLegionBuff != 0.0
    private val wearingBobbin: Boolean get() = armorBobbinBuff != 0.0

    private data class ArmorData(
        val legion: Int,
        val bobbin: Int,
    )

    private val armorDataCache = TimeLimitedCache<String, ArmorData>(5.seconds)

    private var display: List<Renderable>? = null

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<ItemsJson>("Items").distanceEnchantData
        val legion = data["LEGION"]
        legionDistance = legion?.distance ?: 30.0
        legionLimit = legion?.maxAmount ?: 20
        legionMult = legion?.perStackMultiplier ?: 0.07

        val bobbin = data["BOBBIN"]
        bobbersDistance = bobbin?.distance ?: 30.0
        bobbersLimit = bobbin?.maxAmount ?: 5
        bobbersMult = bobbin?.perStackMultiplier ?: 0.2

        display = null
    }

    @OptIn(PollingHandler::class)
    @HandleEvent(onlyOnSkyblock = true)
    private fun onTick() {
        if (!isEnabled()) return
        val bobbers = EntityUtils.getEntitiesNearby<FishingHook>(bobbersDistance).size
        val players = EntityUtils.getEntitiesNearby<Player>(legionDistance).count {
            !it.isLocalPlayer && it.isRealPlayer()
        }
        nearbyBobbers = modifyValue(nearbyBobbers, bobbers.coerceAtMost(bobbersLimit))
        nearbyPlayers = modifyValue(nearbyPlayers, players.coerceAtMost(legionLimit))
    }

    @OptIn(PollingHandler::class)
    @HandleEvent(onlyOnSkyblock = true)
    private fun onSecondPassed() {
        if (!isEnabled()) return
        val armor = InventoryUtils.getArmor()
        var newLegionBuff = 0.0
        var newBobbinBuff = 0.0
        for (piece in armor) {
            if (piece == null) continue
            val uuid = piece.getItemUuid() ?: continue
            val data = armorDataCache.getOrPut(uuid) {
                val enchants = piece.getHypixelEnchantments() ?: return@getOrPut ArmorData(0, 0)
                val legion = enchants["ultimate_legion"] ?: 0
                val bobbin = enchants["ultimate_bobbin_time"] ?: 0
                ArmorData(legion, bobbin)
            }
            newLegionBuff += data.legion * legionMult
            newBobbinBuff += data.bobbin * bobbersMult
        }
        armorLegionBuff = modifyValue(armorLegionBuff, newLegionBuff)
        armorBobbinBuff = modifyValue(armorBobbinBuff, newBobbinBuff)
    }

    private fun <T> modifyValue(old: T, new: T): T {
        if (old != new) display = null
        return new
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onGuiRenderOverlay() {
        if (!isEnabled()) return
        val renderables = display ?: createRenderable().also { display = it }
        config.position.renderRenderables(renderables, posLabel = "Legion Bobbin Display")
    }

    private fun createRenderable() = buildList {
        if (!config.hideWithoutEnchant || wearingLegion) {
            add(
                componentBuilder {
                    append("Legion: ") {
                        withColor(ChatFormatting.LIGHT_PURPLE)
                        bold = true
                    }
                    appendWithColor("$nearbyPlayers ", ChatFormatting.AQUA)
                    appendWithColor(
                        "(${(armorLegionBuff * nearbyPlayers).roundTo(2)}%)",
                        ChatFormatting.GRAY,
                    )
                }
            )
        }
        if (!config.hideWithoutEnchant || wearingBobbin) {
            add(
                componentBuilder {
                    append("Bobbin': ") {
                        withColor(ChatFormatting.DARK_AQUA)
                        bold = true
                    }
                    appendWithColor("$nearbyBobbers ", ChatFormatting.AQUA)
                    appendWithColor(
                        "(${(armorBobbinBuff * nearbyBobbers).roundTo(2)}%)",
                        ChatFormatting.GRAY,
                    )
                }
            )
        }
    }.toRenderables()

    private fun isEnabled() = config.enabled
}
