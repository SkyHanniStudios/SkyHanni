package at.hannibal2.skyhanni.features.misc.limbo

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.events.InventoryOpenEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.render.gui.ReplaceItemEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatDoubleOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.findMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.itemType
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.network.chat.Component
import net.minecraft.world.SimpleContainer
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object LimboPlaytime {
    private var modifiedList = emptyList<Component>()
    private var setMinutes = false
    private val patternGroup = RepoPattern.group("misc.limbo.tooltip")

    @RegexTest("28 minutes")
    private val minutesPattern by patternGroup.pattern(
        "minutes.new",
        "(?<minutes>[\\d.,]+) minutes.*$",
    )

    @RegexTest(
        "687.7 hours",
        "304.7 hours",
        "61 hours",
        "21.1 hours",
    )
    private val hoursPattern by patternGroup.pattern(
        "hours.new",
        "(?<hours>[\\d.,]+) hours.*$",
    )

    private var wholeMinutes = 0
    private var hoursString: String = ""

    private val storage get() = ProfileStorageData.playerSpecific?.limbo
    private val enabled get() = SkyHanniMod.feature.misc.showLimboTimeInPlaytimeDetailed

    private val itemID = "ENDER_PEARL".toInternalName()
    private const val ITEM_NAME = "§aLimbo"
    private var limboItem: SafeItemStack? = null
    private var lastCreateCooldown = SimpleTimeMark.farPast()

    @HandleEvent
    private fun replaceItem(event: ReplaceItemEvent) {
        if (!enabled) return
        if (event.inventory !is SimpleContainer) return
        // TODO replace with InventoryDetector
        if (InventoryUtils.openInventoryName() != "Detailed /playtime") return
        if (event.slot != 43) return
        val playtime = storage?.playtime ?: 0
        if (playtime < 60) return

        val item = limboItem?.takeIf { lastCreateCooldown.passedSince() <= 3.seconds } ?: run {
            lastCreateCooldown = SimpleTimeMark.now()
            ItemUtils.createItemStack(
                itemID.getItemStack().itemType,
                ITEM_NAME,
                createItemLore(),
            )
        }
        limboItem = item
        event.replace(item)
    }

    private fun createItemLore(): Array<String> = when {
        wholeMinutes >= 60 -> arrayOf(
            "§7Playtime: §a${wholeMinutes.addSeparators()} minutes",
            "§7Or: §b$hoursString hours",
        )

        wholeMinutes == 1 -> arrayOf("§7Playtime: §a$wholeMinutes minute")

        else -> arrayOf("§7Playtime: §a$wholeMinutes minutes")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onToolTip(event: ToolTipTextEvent) {
        if (!enabled) return
        // TODO replace with InventoryDetector
        if (!InventoryUtils.openInventoryName().startsWith("Detailed /playtime")) return
        if (event.slot?.containerSlot != 4) return
        val playtime = storage?.playtime ?: 0
        if (playtime <= 120) return

        val lore = event.toolTip
        val hoursList = lore.filter { hoursPattern.matches(it) }.toMutableList()
        val minutesList = lore.filter { minutesPattern.matches(it) }.toMutableList()

        addLimbo(hoursList, minutesList)
        remakeList(event.toolTip, minutesList, hoursList)
    }

    @HandleEvent
    private fun onInventoryOpen(event: InventoryOpenEvent) {
        if (event.inventoryName != "Detailed /playtime") return
        val playtime = (storage?.playtime ?: 0).seconds
        if (playtime < 60.seconds) return
        wholeMinutes = playtime.inWholeMinutes.toInt()
        hoursString = formatMinutesAsHours(wholeMinutes)
    }

    private fun formatMinutesAsHours(minutes: Int): String {
        // +3 is half the divisor, so the integer division rounds instead of truncating
        val tenthsOfHour = (minutes + 3) / 6
        val hours = tenthsOfHour / 10
        val decimal = tenthsOfHour % 10
        return if (decimal == 0) "$hours" else "$hours.$decimal"
    }

    private fun addLimbo(hoursList: List<Component>, minutesList: List<Component>) {
        val storedPlaytime = storage?.playtime ?: 0
        if (wholeMinutes >= 60) {
            modifiedList = buildList {
                addAll(hoursList)
                add("§5§o§b$hoursString hours §7on Limbo".asComponent())
            }.sortedByDescending {
                hoursPattern.findMatcher(it.string) {
                    group("hours").formatDoubleOrNull() ?: 0.0
                } ?: 0.0
            }
            setMinutes = false
        } else {
            val minutes = storedPlaytime.seconds.inWholeMinutes
            modifiedList = buildList {
                addAll(minutesList)
                add("§5§o§a$minutes minutes §7on Limbo".asComponent())
            }.sortedByDescending {
                minutesPattern.findMatcher(it.string) {
                    group("minutes").formatDoubleOrNull() ?: 0.0
                } ?: 0.0
            }
            setMinutes = true
        }
    }

    private fun remakeList(
        toolTip: MutableList<Component>,
        minutesList: MutableList<Component>,
        hoursList: MutableList<Component>,
    ) {
        val firstList = mutableListOf<Component>()
        val lastList = mutableListOf<Component>()
        var hasPassed = false
        for (line in toolTip) {
            if (!(hoursPattern.matches(line) || minutesPattern.matches(line)) && !hasPassed) {
                firstList.add(line)
            } else hasPassed = true
        }
        hasPassed = false
        for (line in toolTip) {
            if (!(hoursPattern.matches(line) || minutesPattern.matches(line)) && hasPassed) {
                lastList.add(line)
            } else hasPassed = true
        }
        toolTip.clear()
        toolTip.addAll(firstList)
        if (!setMinutes) {
            toolTip.addAll(modifiedList)
            toolTip.addAll(minutesList)
        } else {
            toolTip.addAll(hoursList)
            toolTip.addAll(modifiedList)
        }
        toolTip.addAll(lastList)
    }
}
