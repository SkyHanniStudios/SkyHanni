@file:Suppress("ForbiddenImport")

package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.dev.minecraftconsole.MinecraftConsoleConfig
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Marker
import org.apache.logging.log4j.core.Filter
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.LoggerContext
import org.apache.logging.log4j.core.filter.AbstractFilter
import org.apache.logging.log4j.message.Message

@Suppress("CommentWrapping")
class MinecraftConsoleFilter(private val loggerConfigName: String) : AbstractFilter(
    /* onMatch = */ Filter.Result.ACCEPT,
    /* onMismatch = */ Filter.Result.DENY,
) {

    private val config get() = SkyHanniMod.feature.dev.minecraftConsoles
    private val filterConfig get() = config.consoleFilter

    private val loggerFiltered = SkyHanniLogger("debug/mc_console/filtered")
    private val loggerUnfiltered = SkyHanniLogger("debug/mc_console/unfiltered")

    private val patternBiomeIdBounds = "Biome ID is out of bounds: (\\d+), defaulting to 0 \\(Ocean\\)".toPattern()

    @SkyHanniModule
    companion object {

        fun initLogging() {
            val ctx: LoggerContext = LogManager.getContext(false) as LoggerContext

            for (loggerConfig in ctx.configuration.loggers.values) {
                val loggerName = loggerConfig.name
                loggerConfig.addFilter(MinecraftConsoleFilter(loggerName))
            }
            ctx.configuration.rootLogger.addFilter(MinecraftConsoleFilter("root"))
        }

        @HandleEvent
        private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
            event.move(3, "dev.printUnfilteredDebugs", "dev.minecraftConsoles.printUnfilteredDebugs")
            event.move(3, "dev.logUnfilteredFile", "dev.minecraftConsoles.logUnfilteredFile")
            event.move(
                3,
                "dev.printUnfilteredDebugsOutsideSkyBlock",
                "dev.minecraftConsoles.printUnfilteredDebugsOutsideSkyBlock",
            )
            event.move(3, "dev.printFilteredReason", "dev.minecraftConsoles.printFilteredReason")
            event.move(3, "dev.filterChat", "dev.minecraftConsoles.consoleFilter.filterChat")
            event.move(3, "dev.filterGrowBuffer", "dev.minecraftConsoles.consoleFilter.filterGrowBuffer")
            event.move(3, "dev.filterUnknownSound", "dev.minecraftConsoles.consoleFilter.filterUnknownSound")
            event.move(
                3,
                "dev.filterParticleVillagerHappy",
                "dev.minecraftConsoles.consoleFilter.filterParticleVillagerHappy",
            )
            event.move(
                3,
                "dev.filterAmsHelperTransformer",
                "dev.minecraftConsoles.consoleFilter.filterAmsHelperTransformer",
            )
            event.move(3, "dev.filterAsmHelperApplying", "dev.minecraftConsoles.consoleFilter.filterAsmHelperApplying")
            event.move(3, "dev.filterBiomeIdBounds", "dev.minecraftConsoles.consoleFilter.filterBiomeIdBounds")
            event.move(3, "dev.filterScoreboardErrors", "dev.minecraftConsoles.consoleFilter.filterScoreboardErrors")
            event.move(3, "dev.filterOptiFine", "dev.minecraftConsoles.consoleFilter.filterOptiFine")
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount")
    override fun filter(event: LogEvent?): Filter.Result {
        if (event == null) return Filter.Result.ACCEPT

        val loggerName = event.loggerName
        if (loggerName == "SkyHanni") return Filter.Result.ACCEPT

        val message = event.message
        val formattedMessage = message.formattedMessage
        val thrown = event.thrown

        if (filterConfig.filterChat && formattedMessage.startsWith("[CHAT] ")) {
            filterConsole("chat")
            return Filter.Result.DENY
        }
        if (filterConfig.filterGrowBuffer && formattedMessage.startsWith("Needed to grow BufferBuilder buffer: Old size ")) {
            filterConsole("Grow BufferBuilder buffer")
            return Filter.Result.DENY
        }
        if (filterConfig.filterUnknownSound && formattedMessage.startsWith("Unable to play unknown soundEvent: minecraft:")) {
            filterConsole("Unknown soundEvent (minecraft:)")
            return Filter.Result.DENY
        }
        // TODO testing
        if (filterConfig.filterParticleVillagerHappy && formattedMessage == "Could not spawn particle effect VILLAGER_HAPPY") {
            filterConsole("particle VILLAGER_HAPPY")
            return Filter.Result.DENY
        }

        if (filterConfig.filterOptiFine) {
            if (formattedMessage.startsWith("[OptiFine] CustomItems: ")) {
                filterConsole("OptiFine CustomItems")
                return Filter.Result.DENY
            }
            if (formattedMessage.startsWith("[OptiFine] ConnectedTextures: ")) {
                filterConsole("OptiFine ConnectedTextures")
                return Filter.Result.DENY
            }
        }
        if (loggerName == "AsmHelper" && filterConfig.filterAmsHelperTransformer) {
            if (formattedMessage.startsWith("Transforming class ")) {
                filterConsole("AsmHelper Transforming")
                return Filter.Result.DENY
            }
            if (filterConfig.filterAsmHelperApplying && formattedMessage.startsWith("Applying AsmWriter ModifyWriter")) {
                filterConsole("AsmHelper Applying AsmWriter")
                return Filter.Result.DENY
            }
        }

        // TODO find a way to load the filter earlier to filter these messages too
//        if (loggerName == "LaunchWrapper") {
//            //The jar file C:\Users\Lorenz\AppData\Roaming\.minecraft\libraries\org\lwjgl\lwjgl\lwjgl\2.9.4-nightly-20150209\lwjgl-2.9.4-nightly-20150209.jar has a security seal for path org.lwjgl.opengl, but that path is defined and not secure
//            if (formattedMessage.startsWith("The jar file ")) {
//                if (formattedMessage.endsWith(
//                        ".jar has a security seal for path org.lwjgl.opengl, " +
//                                "but that path is defined and not secure"
//                    )
//                ) {
//                    filterConsole("LaunchWrapper org.lwjgl.opengl security seal")
//                    return Filter.Result.DENY
//                }
//                if (formattedMessage.endsWith(
//                        ".jar has a security seal for path org.lwjgl, " +
//                                "but that path is defined and not secure"
//                    )
//                ) {
//                    filterConsole("LaunchWrapper org.lwjgl security seal")
//                    return Filter.Result.DENY
//                }
//            }
//        }
//        if (loggerName == "mixin") {
//            if (formattedMessage.startsWith("Mixing ") && formattedMessage.contains(" into ")) {
//                filterConsole("Mixing")
//                return Filter.Result.DENY
//            }
//        }
        if (filterConfig.filterBiomeIdBounds) {
            patternBiomeIdBounds.matchMatcher(formattedMessage) {
                filterConsole("Biome ID bounds")
                return Filter.Result.DENY
            }
        }

        if (filterConfig.filterInvalidSkinSignature && (
                formattedMessage.startsWith("Failed to verify signature on property") ||
                    formattedMessage.startsWith("Profile contained invalid signature for textures property") ||
                    formattedMessage.startsWith("Malformed signature encoding on property")
                )
        ) {
            filterConsole("invalid skin signature")
            return Filter.Result.DENY
        }

        if (filterConfig.filterDynamicTransformsUbo &&
            formattedMessage.startsWith("Resizing Dynamic Transforms UBO")
        ) {
            filterConsole("dynamic transforms UBO resize")
            return Filter.Result.DENY
        }

        if (filterConfig.filterCommandAmbiguity &&
            loggerName.endsWith("ClientCommandInternals") &&
            formattedMessage.startsWith("Ambiguity between arguments [")
        ) {
            filterConsole("command ambiguity")
            return Filter.Result.DENY
        }

        if (filterConfig.filterNarratorError &&
            formattedMessage.startsWith("Error while loading the narrator")
        ) {
            filterConsole("narrator load error")
            return Filter.Result.DENY
        }

        if (filterConfig.filterMixinMessages && loggerName == "FabricLoader/Mixin") {
            filterConsole("mixin message")
            return Filter.Result.DENY
        }

        if (filterConfig.filterUnknownTeam &&
            formattedMessage.startsWith("Received packet for unknown team ")
        ) {
            filterConsole("unknown team packet")
            return Filter.Result.DENY
        }

        if (filterConfig.filterUnknownPassengers &&
            formattedMessage == "Received passengers for unknown entity"
        ) {
            filterConsole("unknown entity passengers")
            return Filter.Result.DENY
        }

        if (filterConfig.filterMissingTextureReferences &&
            formattedMessage.startsWith("Missing texture references in model ")
        ) {
            filterConsole("missing texture references")
            return Filter.Result.DENY
        }

        if (filterConfig.filterAtlasCreated &&
            formattedMessage.startsWith("Created: ") &&
            formattedMessage.endsWith("-atlas")
        ) {
            filterConsole("texture atlas created")
            return Filter.Result.DENY
        }

        if (filterConfig.filterExistingTeam &&
            formattedMessage.startsWith("Requested creation of existing team ")
        ) {
            filterConsole("existing team creation")
            return Filter.Result.DENY
        }

        if (filterConfig.filterChunkSectionsUbo &&
            formattedMessage.startsWith("Resizing Chunk Sections UBO")
        ) {
            filterConsole("chunk sections UBO resize")
            return Filter.Result.DENY
        }

        if (filterScoreboardErrors(event)) return Filter.Result.DENY

        if (!config.printUnfilteredDebugs) return Filter.Result.ACCEPT
        if (!config.printUnfilteredDebugsOutsideSkyBlock && !SkyBlockUtils.inSkyBlock) return Filter.Result.ACCEPT
        if (formattedMessage == "filtered console: ") return Filter.Result.ACCEPT

        debug(" ")
        debug("filter 4/event ('$loggerConfigName'/'$loggerName')")
        debug("formattedMessage: '$formattedMessage'")
        val threadName = event.threadName
        debug("threadName: '$threadName'")
        val level = event.level
        debug("level: '$level'")
        val marker = event.marker
        if (marker != null) {
            val name = marker.name
            debug("marker name: '$name'")
        } else {
            debug("marker is null")
        }
        debug("thrown: '$thrown'")
        if (thrown != null && thrown.stackTrace.isNotEmpty()) {
            var element = thrown.stackTrace[0]
            debug("thrown first element: '$element'")
            val cause = thrown.cause
            if (cause != null) {
                debug("throw cause: '$cause'")
                if (cause.stackTrace.isNotEmpty()) {
                    element = cause.stackTrace[0]
                    debug("thrown cause first element: '$element'")
                } else {
                    debug("thrown cause has no elements")
                }
            }
        }
        debug(" ")

        return Filter.Result.ACCEPT
    }

    private fun filterScoreboardErrors(event: LogEvent?): Boolean {
        val thrown = event?.thrown
        if (thrown != null && filterConfig.filterScoreboardErrors) {
            val cause = thrown.cause
            if (cause != null && cause.stackTrace.isNotEmpty()) {
                val first = cause.stackTrace[0]
                val firstName = first.toString()
                if (firstName == "net.minecraft.scoreboard.Scoreboard.removeTeam(Scoreboard.java:229)" ||
                    firstName == "net.minecraft.scoreboard.Scoreboard.removeTeam(Scoreboard.java:262)" ||
                    firstName == "net.minecraft.scoreboard.Scoreboard.removeTeam(Scoreboard.java:240)"
                ) {
                    filterConsole("NullPointerException at Scoreboard.removeTeam")
                    return true
                }
                if (firstName == "net.minecraft.scoreboard.Scoreboard.createTeam(Scoreboard.java:218)") {
                    filterConsole("IllegalArgumentException at Scoreboard.createTeam")
                    return true
                }
                if (firstName == "net.minecraft.scoreboard.Scoreboard.removeObjective(Scoreboard.java:179)" ||
                    firstName == "net.minecraft.scoreboard.Scoreboard.removeObjective(Scoreboard.java:198)" ||
                    firstName == "net.minecraft.scoreboard.Scoreboard.removeObjective(Scoreboard.java:186)"
                ) {
                    filterConsole("IllegalArgumentException at Scoreboard.removeObjective")
                    return true
                }
            }
            if (thrown.toString().contains(" java.lang.IllegalArgumentException: A team with the name '")) {
                filterConsole("IllegalArgumentException because scoreboard team already exists")
                return true
            }
        }
        return false
    }

    /**
     * This intentionally uses [org.slf4j.Logger.info] over [org.slf4j.Logger.debug] because
     * printing to the console is guarded by [MinecraftConsoleConfig.printUnfilteredDebugs]
     */
    private fun debug(text: String) {
        if (config.logUnfilteredFile) {
            loggerUnfiltered.log(text)
        } else {
            SkyHanniLogger.logger.info(text)
        }
    }

    private fun filterConsole(message: String) {
        loggerFiltered.log(message)
        if (config.printFilteredReason) {
            ChatUtils.consoleLog("filtered console: $message")
        }
    }

    override fun filter(
        logger: Logger?,
        level: Level?,
        marker: Marker?,
        msg: String?,
        vararg params: Any?,
    ): Filter.Result {
        return Filter.Result.ACCEPT
    }

    override fun filter(
        logger: Logger?,
        level: Level?,
        marker: Marker?,
        msg: Any?,
        t: Throwable?,
    ): Filter.Result {
        return Filter.Result.ACCEPT
    }

    override fun filter(
        logger: Logger?,
        level: Level?,
        marker: Marker?,
        msg: Message?,
        t: Throwable?,
    ): Filter.Result {
        return Filter.Result.ACCEPT
    }
}
