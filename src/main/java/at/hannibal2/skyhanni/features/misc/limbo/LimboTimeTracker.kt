package at.hannibal2.skyhanni.features.misc.limbo

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.MessageSendToServerEvent
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiServerChangeEvent
import at.hannibal2.skyhanni.features.achievements.AchievementManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LocationUtils.isPlayerInside
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.append
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.bold
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.ChatFormatting
import net.minecraft.world.phys.AABB
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

@SkyHanniModule
object LimboTimeTracker {

    private const val LIMBO_ACHIEVEMENT = "Limbo Time"

    private val storage get() = ProfileStorageData.playerSpecific?.limbo
    private val config get() = SkyHanniMod.feature.misc

    // TODO reshape to data class, use Resettable
    private var limboJoinTime = SimpleTimeMark.farPast()
    private val inLimbo get() = inRealLimbo || inFakeLimbo
    private var inRealLimbo = false
    private var inBedWarsLobby = false
    private var inFakeLimbo = false
    private var shownPB = false
    private var oldPB: Duration = 0.seconds
    private var userLuck: Float = 0f
    private const val USER_LUCK_MULTIPLIER = 0.000810185F
    private const val FIRE_MULTIPLIER = 1.01F
    private var onFire = false

    private val bedWarsLobbyLimbo = AABB(-662.0, 43.0, -76.0, -619.0, 86.0, -27.0)

    @HandleEvent
    fun onServerChange(event: HypixelApiServerChangeEvent) {
        val wasInLimbo = inLimbo

        inRealLimbo = event.serverName == "limbo"
        inBedWarsLobby = event.lobbyName?.startsWith("bedwarslobby") == true
        inFakeLimbo = false

        updateLimboState(wasInLimbo)
    }

    @HandleEvent
    private fun onTick() {
        val wasInLimbo = inLimbo
        if (!wasInLimbo && !inBedWarsLobby) return
        inFakeLimbo = inBedWarsLobby && bedWarsLobbyLimbo.isPlayerInside()
        updateLimboState(wasInLimbo)
        if (inLimbo) {
            onFire = MinecraftCompat.localPlayerOrThrow.isOnFire
        }
    }

    private val personalBestTask = ScheduledTask("limbo personal best") { showPersonalBest() }

    private fun schedulePersonalBest() {
        val personalBest = storage?.personalBest?.takeIf { it != 0 } ?: return
        if (inLimbo && !shownPB) personalBestTask.schedule(limboJoinTime + personalBest.seconds)
    }

    @HandleEvent
    private fun onConfigLoad() = schedulePersonalBest()

    private fun showPersonalBest() {
        shownPB = true
        oldPB = (storage?.personalBest ?: 0).seconds
        ChatUtils.chat(
            componentBuilder {
                append("PERSONAL BEST") {
                    bold = true
                    withColor(ChatFormatting.LIGHT_PURPLE)
                }
                withColor(ChatFormatting.WHITE)
                append("! You've surpassed your previous record of ")
                appendWithColor("$oldPB", ChatFormatting.YELLOW)
                append("!")
            },
        )
        ChatUtils.chat(
            componentBuilder {
                append("Keep it up!")
                withColor(ChatFormatting.WHITE)
            },
        )
    }

    @HandleEvent
    fun onWorldChange() {
        val wasInLimbo = inLimbo
        inRealLimbo = false
        inBedWarsLobby = false
        inFakeLimbo = false
        if (wasInLimbo) leaveLimbo()
    }

    @HandleEvent
    fun onMessageSendToServer(event: MessageSendToServerEvent) {
        if (event.message.startsWith("/playtime") && inLimbo) {
            event.cancel()
            printStats(true)
        }
    }

    @HandleEvent
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!config.showTimeInLimbo || !inLimbo) return
        val duration = limboJoinTime.passedSince().format()
        val display = Renderable.text("§eIn Limbo since §b$duration")
        config.showTimeInLimboPosition.renderRenderable(display, posLabel = "Limbo Time Tracker")
    }

    @HandleEvent
    fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val achievement = Achievement(
            name = "Forgot to turn off the PC".asComponent(),
            description = componentBuilder {
                append("Spend 6 hours in limbo at once! ")
                append("What a waste of electricity :(") {
                    withColor(ChatFormatting.DARK_GRAY)
                }
            },
            userLuckAmount = 6f,
        )
        event.register(achievement, LIMBO_ACHIEVEMENT)
    }

    private fun enterLimbo() {
        limboJoinTime = SimpleTimeMark.now()
        onFire = MinecraftCompat.localPlayerOrThrow.isOnFire
        schedulePersonalBest()
    }

    private fun leaveLimbo() {
        personalBestTask.cancel()
        val passedSince = limboJoinTime.passedSince()
        val duration = passedSince.format()
        val currentPB = (storage?.personalBest ?: 0).seconds
        val oldLuck = storage?.userLuck ?: 0f
        if (passedSince > 6.hours || currentPB > 6.hours) AchievementManager.completeAchievement(LIMBO_ACHIEVEMENT)
        if (config.showTimeInLimbo) {
            if (passedSince > currentPB) {
                oldPB = currentPB
                storage?.personalBest = passedSince.toInt(DurationUnit.SECONDS)
                userLuck = ((storage?.personalBest ?: 0) * USER_LUCK_MULTIPLIER).roundTo(2)
                if (onFire) userLuck *= FIRE_MULTIPLIER
                ChatUtils.chat("§fYou were in Limbo for §e$duration§f! §d§lPERSONAL BEST§r§f!")
                if (oldPB != 0.seconds) {
                    ChatUtils.chat("§fYour previous Personal Best was §e$oldPB.")
                }
            } else {
                ChatUtils.chat("§fYou were in Limbo for §e$duration§f.")
            }
            if (userLuck > oldLuck) {
                if (onFire) {
                    ChatUtils.chat(
                        "§fYour §aPersonal Bests§f perk is now granting you " +
                            "§a+${userLuck.roundTo(2)}§c✴ §aSkyHanni User Luck§f! ",
                    )
                } else {
                    ChatUtils.chat(
                        "§fYour §aPersonal Bests§f perk is now granting you " +
                            "§a+${userLuck.roundTo(2)}✴ SkyHanni User Luck§f!",
                    )
                }
                storage?.userLuck = userLuck
            }
        }
        storage?.playtime = storage?.playtime?.plus(passedSince.toInt(DurationUnit.SECONDS)) ?: 0
        onFire = false
        shownPB = false
    }

    private fun updateLimboState(wasInLimbo: Boolean) {
        when {
            inLimbo && !wasInLimbo -> enterLimbo()
            !inLimbo && wasInLimbo -> leaveLimbo()
        }
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(27, fromPath = "misc.limboTimePB", toPath = "#player.personalBest")
    }

    fun printStats(onlyPlaytime: Boolean = false) {
        val timeInLimbo: Int = if (inLimbo) limboJoinTime.passedSince().inWholeSeconds.toInt() else 0
        val playtime: Int = if (inLimbo) (
            storage?.playtime ?: 0
            ) + limboJoinTime.passedSince().inWholeSeconds.toInt()
        else storage?.playtime ?: 0

        if (onlyPlaytime) {
            ChatUtils.chat("§aYou have ${playtime / 3600} hours and ${playtime % 3600 / 60} minutes playtime!", false)
        } else {
            val currentPB = storage?.personalBest ?: 0
            val userLuck = storage?.userLuck ?: 0f
            val limboPB: Int = if (currentPB < timeInLimbo) timeInLimbo else currentPB
            var luckString = tryTruncateFloat(userLuck.roundTo(2))
            if (userLuck > 0) luckString = "+$luckString"
            var firstMessage =
                "§fYour current PB is §e${limboPB.seconds}§f, granting you §a$luckString✴ SkyHanni User Luck§f!"
            val secondMessage = "§fYou have §e${playtime.seconds} §fof playtime!"
            if (userLuck == Float.POSITIVE_INFINITY || userLuck == Float.NEGATIVE_INFINITY) {
                firstMessage = "$firstMessage §Zwhat"
            }
            ChatUtils.chat(firstMessage)
            ChatUtils.chat(secondMessage)
        }
    }

    @HandleEvent
    fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Limbo")
        if (!inLimbo) {
            event.addIrrelevant("not in limbo")
            return
        }

        event.addData {
            add("inLimbo: $inLimbo")
            add("isLimboFake: $inFakeLimbo")
            add("since: ${limboJoinTime.passedSince()}")
        }
    }

    private fun tryTruncateFloat(input: Float): String = input.toString().let {
        if (it.endsWith(".0")) it.dropLast(2)
        else it
    }

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shlimbostats") {
            description = "Prints your Limbo Stats.\n §7This includes your Personal Best, Playtime, and §aSkyHanni User Luck§7!"
            category = CommandCategory.USERS_ACTIVE
            simpleCallback { printStats() }
        }
    }
}
