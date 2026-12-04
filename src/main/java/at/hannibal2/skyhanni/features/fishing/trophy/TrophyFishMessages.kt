package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.ChatMessagesConfig.DesignFormat
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.fishing.TrophyFishCaughtEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFishManager.getTooltip
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.ordinal
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object TrophyFishMessages {
    private val config get() = SkyHanniMod.feature.fishing.trophyFishing.chatMessages

    /**
     * REGEX-TEST:  TROPHY FISH! You caught Blobfish BRONZE!
     * REGEX-TEST:  TROPHY FISH! You caught Lavahorse SILVER!
     * REGEX-TEST:  TROPHY FISH! You caught a Golden Fish BRONZE!
     */
    private val trophyFishPattern by RepoPattern.pattern(
        "fishing.trophy.trophyfish.colorless",
        "\uE02A TROPHY FISH! You caught (?:a )?(?<displayName>[\\w -]+) (?<displayRarity>[A-Z]+)!",
    )

    private fun getCaughtFishDataOrNull(cleanChatMessage: String): Pair<TrophyFish, TrophyRarity>? =
        trophyFishPattern.matchMatcher(cleanChatMessage) {
            val resolvedRarity = TrophyRarity.getByName(group("displayRarity")) ?: return@matchMatcher null
            val resolvedFish = TrophyFish.getByDisplayNameOrNull(group("displayName")) ?: return@matchMatcher null
            resolvedFish to resolvedRarity
        }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        val (caughtTrophyFish, caughtTrophyRarity) = getCaughtFishDataOrNull(event.cleanMessage) ?: return
        val internalName = caughtTrophyFish.getInternalNameOrNull(caughtTrophyRarity) ?: return

        val trophyFishes = TrophyFishManager.caughtTrophyFish ?: return
        val trophyFishCounts = trophyFishes.getOrPut(caughtTrophyFish, ::enumMapOf)
        val amount = trophyFishCounts.addOrPut(caughtTrophyRarity, 1)
        TrophyFishCaughtEvent(TrophyFishType.of(caughtTrophyFish), internalName, caughtTrophyRarity).post()

        if (shouldBlockTrophyFish(caughtTrophyRarity, amount)) {
            event.blockedReason = "low_trophy_fish"
            return
        }

        if (config.duplicateHider) buildString {
            append(internalName.repoItemName)
            append(caughtTrophyRarity)
        }.let { event.chatLineId = it.hashCode() }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Modify) {
        val (caughtTrophyFish, caughtTrophyRarity) = getCaughtFishDataOrNull(event.cleanMessage) ?: return

        val trophyFishes = TrophyFishManager.caughtTrophyFish ?: return
        val trophyFishCounts = trophyFishes.getOrPut(caughtTrophyFish, ::enumMapOf)
        val amount = trophyFishCounts[caughtTrophyRarity] ?: 1

        val displayName = caughtTrophyFish.displayName
        val displayRarity = caughtTrophyRarity.formattedString.uppercase()
        val needsTitle = when (caughtTrophyRarity) {
            TrophyRarity.GOLD -> config.goldAlert
            TrophyRarity.DIAMOND -> config.diamondAlert
            else -> false
        }
        if (needsTitle) {
            TitleManager.sendTitle("$displayName ${caughtTrophyRarity.name} §8$amount§c!")
            if (config.playSound) SoundUtils.playBeepSound()
        }

        val edited = if (config.enabled) {
            val designFormat = when (config.design) {
                DesignFormat.STYLE_1 -> if (amount == 1) "§c§lFIRST §r$displayRarity $displayName"
                else "§7$amount${amount.ordinal()} §r$displayRarity $displayName"

                DesignFormat.STYLE_2 -> "§bYou caught a $displayName $displayRarity§b. §7(${amount.addSeparators()})"
                else -> "§bYou caught your ${amount.addSeparators()}${amount.ordinal()} $displayRarity $displayName§b."
            }
            "§6${SkyblockStat.TROPHY_CHANCE.icon} §6§lTROPHY FISH! $designFormat".asComponent()
        } else event.chatComponent.copy()

        if (config.totalAmount) {
            val total = trophyFishCounts.sumAllValues()
            edited.append(" §7(${total.addSeparators()}${total.ordinal()} total)")
        }

        if (config.tooltip) getTooltip(caughtTrophyFish)?.let(edited::toFlatList)

        event.replaceComponent(edited, "TROPHY_FISH")
    }

    private fun shouldBlockTrophyFish(rarity: TrophyRarity, amount: Int) = amount != 1 && when (rarity) {
        TrophyRarity.BRONZE -> config.bronzeHider
        TrophyRarity.SILVER -> config.silverHider
        else -> false
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "fishing.trophyCounter", "fishing.trophyFishing.chatMessages.enabled")
        event.move(2, "fishing.trophyDesign", "fishing.trophyFishing.chatMessages.design")
        event.move(2, "fishing.trophyFishTotalAmount", "fishing.trophyFishing.chatMessages.totalAmount")
        event.move(2, "fishing.trophyFishTooltip", "fishing.trophyFishing.chatMessages.tooltip")
        event.move(2, "fishing.trophyFishDuplicateHider", "fishing.trophyFishing.chatMessages.duplicateHider")
        event.move(2, "fishing.trophyFishBronzeHider", "fishing.trophyFishing.chatMessages.bronzeHider")
        event.move(2, "fishing.trophyFishSilverHider", "fishing.trophyFishing.chatMessages.silverHider")
    }
}
