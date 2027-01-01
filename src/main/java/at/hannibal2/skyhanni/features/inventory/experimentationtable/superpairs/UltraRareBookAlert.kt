package at.hannibal2.skyhanni.features.inventory.experimentationtable.superpairs

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.ExperimentationTableApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.experiments.TableRareUncoverEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SoundUtils.createSound
import at.hannibal2.skyhanni.utils.SoundUtils.playSound
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.obfuscated
import net.minecraft.ChatFormatting
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object UltraRareBookAlert {
    private val config get() = SkyHanniMod.feature.inventory.experimentationTable
    private val dragonSound by lazy { createSound("entity.ender_dragon.growl", 1f, isWarning = true) }

    private var enchantsFound = false

    private var lastNotificationTime = SimpleTimeMark.farPast()
    // Carries isBook from onTableRareUncover into onChestGuiRender, which polls
    // lastNotificationTime rather than receiving the event directly.
    private var lastUncoveredWasBook = true

    private fun notification(enchantsName: String, isBook: Boolean) {
        lastNotificationTime = SimpleTimeMark.now()
        dragonSound.playSound()
        val typeLabel = if (isBook) " ULTRA-RARE BOOK! " else " ULTRA-RARE ITEM! "
        ChatUtils.chat(
            componentBuilder {
                append("You have uncovered an ")
                appendWithColor("XX", ChatFormatting.LIGHT_PURPLE) {
                    obfuscated = true
                }
                appendWithColor(typeLabel, ChatFormatting.DARK_PURPLE)
                appendWithColor("XX", ChatFormatting.LIGHT_PURPLE) {
                    obfuscated = true
                }
                append("! You found: ")
                appendWithColor(enchantsName, ChatFormatting.BLUE)
            }
        )
    }

    @HandleEvent(onlyOnIslandTypeTag = [HAS_EXPERIMENT_TABLE])
    private fun onChestGuiRender(event: GuiRenderEvent.ChestGuiOverlayRenderEvent) {
        if (!isEnabled()) return
        if (lastNotificationTime.passedSince() > 5.seconds) return

        TitleManager.sendTitle(
            titleText = if (lastUncoveredWasBook) "§d§kXX§5 ULTRA-RARE BOOK! §d§kXX" else "§d§kXX§5 ULTRA-RARE ITEM! §d§kXX",
            duration = 2.seconds,
            location = TitleManager.TitleLocation.INVENTORY,
        )
    }

    @HandleEvent(onlyOnIslandTypeTag = [HAS_EXPERIMENT_TABLE])
    private fun onTableRareUncover(event: TableRareUncoverEvent) {
        if (enchantsFound || !isEnabled()) return
        lastUncoveredWasBook = event.isBook
        notification(event.dropName, event.isBook)
        enchantsFound = true
    }

    @HandleEvent(onlyOnIslandTypeTag = [HAS_EXPERIMENT_TABLE])
    private fun onInventoryClose(event: InventoryCloseEvent) {
        enchantsFound = false
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(59, "inventory.helper.enchanting.ultraRareBookAlert", "inventory.experimentationTable.ultraRareBookAlert")

        val pathBase = "inventory.experimentationTable"
        event.move(93, "$pathBase.ultraRareBookAlert", "$pathBase.superpairs.ultraRareBookAlert")
    }

    private fun isEnabled() = config.superpairs.ultraRareBookAlert && ExperimentationTableApi.inSuperpairs
}
