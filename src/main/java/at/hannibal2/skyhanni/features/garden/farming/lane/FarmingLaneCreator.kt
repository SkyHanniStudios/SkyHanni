package at.hannibal2.skyhanni.features.garden.farming.lane

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.events.garden.farming.CropClickEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.garden.CropType
import at.hannibal2.skyhanni.features.garden.CropType.Companion.isTimeFlower
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.features.garden.farming.lane.FarmingLaneApi.getValue
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlin.math.min

@SkyHanniModule
object FarmingLaneCreator {
    val config get() = FarmingLaneApi.config

    var detection = false
    private var start: LorenzVec? = null
    private var lastLocation: LorenzVec? = null
    private var potentialEnd: LorenzVec? = null
    private var crop: CropType? = null
    private var maxDistance = 0.0

    fun commandLaneDetection() {
        detection = !detection
        if (detection) {
            ChatUtils.chat("Enabled lane detection. Farm two layers to detect the lane border position.")
        } else {
            ChatUtils.chat("Stopped lane detection.")
        }
    }

    @HandleEvent
    fun onCropClick(event: CropClickEvent<InteractClickType.LeftClick>) {
        if (!isEnabled()) return

        val location = LocationUtils.playerLocation()

        val lastLocation = lastLocation ?: run {
            start = location
            maxDistance = 0.0
            lastLocation = location
            crop = event.crop
            return
        }

        // if it changes from day to night, no need to reset the lane
        if (crop != event.crop && (!crop.isTimeFlower() || !event.crop.isTimeFlower())) {
            ChatUtils.chat("Different crop broken, stopping lane detection")
            reset()
            return
        }
        if (lastLocation.distance(location) < 0.5) return

        this.lastLocation = location
        val start = start ?: error("start can not be null")
        val distance = start.distance(location)
        if (distance > maxDistance) {
            maxDistance = distance
            potentialEnd = null
        } else {
            val potentialEnd = potentialEnd ?: run {
                potentialEnd = location
                return
            }
            if (potentialEnd.distance(location) > 2) {
                val crop = crop ?: error("crop can not be null")
                saveLane(start, potentialEnd, crop)
            }
        }
    }

    private fun saveLane(a: LorenzVec, b: LorenzVec, crop: CropType) {
        val lane = createLane(a, b)
        val lanes = FarmingLaneApi.lanes ?: return
        if (crop.isTimeFlower()) {
            lanes[CropType.SUNFLOWER] = lane
            lanes[CropType.MOONFLOWER] = lane
        } else {
            lanes[crop] = lane
        }
        FarmingLaneApi.currentLane = lane
        ChatUtils.chat("${crop.cropName} lane saved! Farming Lane features are now working.")
        reset()
    }

    private fun createLane(a: LorenzVec, b: LorenzVec): FarmingLane {
        val diffX = a.x - b.x
        val diffZ = a.z - b.z
        val direction =
            if (diffZ.absoluteValue > diffX.absoluteValue) FarmingDirection.NORTH_SOUTH else FarmingDirection.EAST_WEST

        val min = min(direction.getValue(a), direction.getValue(b))
        val max = max(direction.getValue(a), direction.getValue(b))

        return FarmingLane(direction, min, max)
    }

    private fun reset() {
        start = null
        lastLocation = null
        crop = null
        maxDistance = 0.0
        detection = false
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return

        start?.let {
            event.drawWaypointFilled(it, LorenzColor.WHITE.toColor(), beacon = true)
            event.drawDynamicText(it, "start", 1.5)
        }
        lastLocation?.let {
            event.drawWaypointFilled(it, LorenzColor.WHITE.toColor(), beacon = true)
            event.drawDynamicText(it, "lastLocation", 1.5)
        }
        potentialEnd?.let {
            event.drawWaypointFilled(it, LorenzColor.WHITE.toColor(), beacon = true)
            event.drawDynamicText(it, "potentialEnd", 1.5)
        }
    }

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shlanedetection") {
            description = "Detect a farming lane in the Garden"
            category = CommandCategory.USERS_ACTIVE
            simpleCallback { commandLaneDetection() }
        }
    }

    private fun isEnabled() = GardenApi.inGarden() && detection
}
