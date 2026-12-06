package at.hannibal2.skyhanni.features.fishing

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.SeaCreatureJson
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.fishing.SeaCreatureFishEvent
import at.hannibal2.skyhanni.features.fishing.seaCreatureXMLGui.SpecificSeaCreatures
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object SeaCreatureManager {
    private var lastDoubleHookTime = SimpleTimeMark.farPast()

    private val seaCreatureMap = mutableMapOf<String, SeaCreature>()
    var allFishingMobs = emptyMap<String, SeaCreature>()
    var allVariants = emptyMap<String, List<String>>()

    private val patternGroup = RepoPattern.group("fishing.seacreature")

    @RegexTest(
        "It's a Double Hook! Woot woot!",
        "It's a Double Hook!",
    )
    private val doubleHookPattern by patternGroup.pattern(
        "doublehook.colorless",
        "It's a Double Hook!(?: Woot woot!)?",
    )

    private val config get() = SkyHanniMod.feature.fishing

    // Does not reset lastDoubleHookTime at the end due to intercepting messages
    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        val message = event.cleanMessage
        if (doubleHookPattern.matches(message)) {
            if (config.compactDoubleHook) {
                event.blockedReason = "double_hook"
            }
            lastDoubleHookTime = SimpleTimeMark.now()
            return
        }
        getSeaCreatureFromMessage(message)?.let {
            val isDoubleHook = wasDoubleHookRecently()
            SeaCreatureFishEvent(it, isDoubleHook).post()

            if (config.seaCreatureTracker.hideChat) {
                event.blockedReason = "sea_creature_tracker"
                lastDoubleHookTime = SimpleTimeMark.farPast()
            }
            return
        }
    }

    // if you can do it better make a pr
    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Modify) {
        val message = event.cleanMessage
        if (doubleHookPattern.matches(message)) {
            lastDoubleHookTime = SimpleTimeMark.now()
            return
        }

        // Does not reset lastDoubleHookTime on fail due to intercepting messages like:
        // Auto pet rule, thunder bottle, reindrake empty line + global message
        val seaCreature = getSeaCreatureFromMessage(message) ?: return

        val isDoubleHook = wasDoubleHookRecently()

        val original = event.chatComponent.copy()
        var edited = original

        if (config.shortenFishingMessage) {
            val name = seaCreature.displayName
            val aOrAn = StringUtils.optionalAn(name.removeColor())
            edited = "§9You caught $aOrAn $name§9!".asComponent()
        }

        if (config.compactDoubleHook && isDoubleHook) {
            edited = when (config.compactDoubleHookPosition) {
                CompactDoubleHookPosition.LEFT ->
                    "§e§lDOUBLE HOOK! ".asComponent().append(edited)

                CompactDoubleHookPosition.RIGHT ->
                    edited.append(" §e§lDOUBLE HOOK!".asComponent())
            }
        }

        lastDoubleHookTime = SimpleTimeMark.farPast()
        if (original == edited) return
        event.replaceComponent(edited, "sea_creature")
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        seaCreatureMap.clear()
        allFishingMobs = emptyMap()

        val data = event.getConstant<Map<String, SeaCreatureJson>>("SeaCreatures")
        val allFishingMobs = mutableMapOf<String, SeaCreature>()

        val variants = mutableMapOf<String, List<String>>()

        for ((variantName, variant) in data) {
            val chatColor = variant.chatColor
            val variantFishes = mutableListOf<String>()
            variants[variantName] = variantFishes
            for ((name, seaCreature) in variant.seaCreatures) {
                val chatMessage = seaCreature.chatMessage
                val fishingExperience = seaCreature.fishingExperience
                val rarity = seaCreature.rarity
                val rare = seaCreature.rare
                val lootshareSphere = seaCreature.lootshareSphereOverride
                val oldNames = seaCreature.oldNames.orEmpty()

                val creature = SeaCreature(name, fishingExperience, chatColor, rare, rarity, lootshareSphere, oldNames)
                seaCreatureMap[chatMessage] = creature
                for (alternateMessage in seaCreature.alternateMessages.orEmpty()) {
                    seaCreatureMap[alternateMessage] = creature
                }
                allFishingMobs[name] = creature
                variantFishes.add(name)
            }
        }
        SeaCreatureManager.allFishingMobs = allFishingMobs
        allVariants = variants
        SpecificSeaCreatures.saveSeaCreatures(SpecificSeaCreatures.updateList())
    }

    private fun wasDoubleHookRecently(): Boolean =
        lastDoubleHookTime.passedSince() <= 100.milliseconds

    private fun getSeaCreatureFromMessage(message: String): SeaCreature? {
        return seaCreatureMap.getOrDefault(message, null)
    }

    enum class CompactDoubleHookPosition(private val displayName: String) {
        LEFT("Left"),
        RIGHT("Right"),
        ;

        override fun toString() = displayName
    }
}
