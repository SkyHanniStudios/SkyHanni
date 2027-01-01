package at.hannibal2.skyhanni.features.event.diana

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.events.diana.BurrowDugEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.ticks
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GriffinPetWarning {
    private val config get() = SkyHanniMod.feature.event.diana
    private var wasCorrectPetAlready = false
    private var isWrongPet = false
    private var isWarning = false
    private var lastWarnTime = SimpleTimeMark.farPast()

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(config.petWarning, SkyHanniMod.feature.dev.debug.assumeMayor) { checkPet() }
    }

    @HandleEvent(priority = HandleEvent.LOW)
    private fun onItemInHandChange() = checkPet()

    @HandleEvent
    private fun onPetChange() = checkPet()

    @HandleEvent
    private fun onMayorChange() = checkPet()

    fun checkPet() {
        val needsGriffinPet = config.petWarning.get() && DianaApi.isDoingDiana() && DianaApi.hasSpadeInHand()
        if (needsGriffinPet && DianaApi.hasGriffinPet()) wasCorrectPetAlready = true
        isWrongPet = needsGriffinPet && !wasCorrectPetAlready
        if (isWrongPet && !isWarning) warn()
    }

    @HandleEvent
    fun onBurrowDug(event: BurrowDugEvent) {
        DelayedRun.runDelayed(2.seconds) {
            wasCorrectPetAlready = false
            checkPet()
        }
    }

    @HandleEvent
    fun onIslandChange(event: IslandChangeEvent) {
        checkPet()
        DelayedRun.runDelayed(5.seconds) {
            wasCorrectPetAlready = false
            checkPet()
        }
    }

    private fun warn() {
        isWarning = isWrongPet
        if (!isWrongPet) return
        ChatUtils.clickToActionOrDisable(
            "Reminder to use a Griffin pet for Mythological Ritual!",
            config::petWarning,
            actionName = "open pets menu",
            action = { HypixelCommands.pet() },
        )
        if (lastWarnTime.passedSince() > 30.seconds) {
            lastWarnTime = SimpleTimeMark.now()
            TitleManager.sendTitle("§cGriffin Pet!")
        }
        DelayedRun.runDelayed(10.ticks, ::warn)
    }
}
