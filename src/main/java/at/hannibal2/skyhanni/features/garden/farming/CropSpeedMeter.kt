package at.hannibal2.skyhanni.features.garden.farming

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.garden.cropmilestones.CropMilestonesApi.getMilestoneCounter
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.SkyHanniTickEvent
import at.hannibal2.skyhanni.events.garden.farming.CropClickEvent
import at.hannibal2.skyhanni.events.garden.farming.CropMilestoneUpdateEvent
import at.hannibal2.skyhanni.features.garden.CropType
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable

@SkyHanniModule
object CropSpeedMeter {

    private var display = emptyList<Renderable>()
    private var currentCrop: CropType? = null
    private var currentBlocks = 0
    private var snapshot = emptyList<String>()

    private var enabled = false
    private var startCrops = emptyMap<CropType, Long>()

    @HandleEvent
    fun onCropClick(event: CropClickEvent) {
        if (!isEnabled()) return
        if (startCrops.isEmpty()) return

        val crop = event.crop
        if (currentCrop != crop) {
            currentCrop = crop
            currentBlocks = 0
            snapshot = emptyList()
        }
        breakBlock()
    }

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onTick(event: SkyHanniTickEvent) {
        if (!isEnabled()) return
        if (!event.isMod(15)) return

        updateDisplay()
    }

    private fun updateDisplay() {
        display = renderDisplay()
    }

    private fun renderDisplay(): List<Renderable> = buildList {
        addString("§7Crop Speed Meter")
        if (startCrops.isEmpty()) {
            return@buildList addString("§cOpen §e/cropmilestones §cto start!")
        }

        if (currentCrop == null) {
            return@buildList addString("§cStart breaking blocks!")
        }
        currentCrop?.let {
            addString(" §7Current ${it.cropName} counter: §e${currentBlocks.addSeparators()}")
        }

        if (snapshot.isNotEmpty()) {
            snapshot.forEach { addString(it) }
        } else {
            addString("§cOpen §e/cropmilestones §cagain to calculate!")
        }
    }

    @HandleEvent
    fun onCropMilestoneUpdate(event: CropMilestoneUpdateEvent) {
        if (!isEnabled()) return
        val counters = mutableMapOf<CropType, Long>()
        for (cropType in CropType.entries) {
            counters[cropType] = cropType.getMilestoneCounter() ?: continue
        }
        if (startCrops.isEmpty()) {
            startCrops = counters
            currentCrop = null
            snapshot = emptyList()
            return
        }

        currentCrop?.let {
            val crops = (it.getMilestoneCounter() ?: 0) - (startCrops[it] ?: 0L)
            val blocks = currentBlocks
            val cropsPerBlocks = (crops.toDouble() / blocks.toDouble()).roundTo(3)

            val list = mutableListOf<String>()
            list.add("")
            list.add("§6Calculation results")
            list.add(" §7Crops collected: " + crops.addSeparators())
            list.add(" §7Blocks broken: " + blocks.addSeparators())
            list.add(" §7Crops per Block: " + cropsPerBlocks.addSeparators())

            val baseDrops = it.baseDrops
            val farmingFortune = (cropsPerBlocks * 100 / baseDrops).roundTo(3)

            list.add(" §7Calculated farming Fortune: §e" + farmingFortune.addSeparators())
            list.add("§cOpen /cropmilestones again to recalculate!")

            snapshot = list
            updateDisplay()
        }
    }

    private fun breakBlock() {
        currentBlocks++
    }

    @HandleEvent
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!isEnabled()) return

        val display = display.takeIfNotEmpty() ?: return
        GardenApi.config.cropSpeedMeterPos.renderRenderables(display, posLabel = "Crop Speed Meter")
    }

    fun isEnabled() = enabled && GardenApi.inGarden()

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shcropspeedmeter") {
            description = "Debugs how many crops you collect over time"
            category = CommandCategory.DEVELOPER_DEBUG
            callback {
                enabled = !enabled
                ChatUtils.chat("Crop Speed Meter " + if (enabled) "§aEnabled" else "§cDisabled")
                startCrops = emptyMap()
            }
        }
    }
}
