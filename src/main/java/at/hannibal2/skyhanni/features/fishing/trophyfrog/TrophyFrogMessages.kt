package at.hannibal2.skyhanni.features.fishing.trophyfrog

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.fishing.TrophyFrogCaughtEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.ordinal
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object TrophyFrogMessages {
    private val config get() = SkyHanniMod.feature.fishing.trophyFrogs.chatMessages

    // Leading run only allows color codes and non-word symbols/glyphs, never player-chat text, so a
    // player typing a fake "TROPHY FROG!" line (with their [rank] name: prefix) can't be counted.
    /**
     * REGEX-TEST: TROPHY FROG! You caught Common Frog BRONZE!
     * REGEX-TEST: TROPHY FROG! You caught a Common Frog BRONZE!
     * REGEX-TEST: §2§lTROPHY FROG! §r§fYou caught a §r§9Common Frog §r§8§lBRONZE§r§f!
     */
    @Suppress("MaxLineLength")
    private val trophyFrogPattern by RepoPattern.pattern(
        "fishing.trophy.trophyfrog",
        "(?<prefix>(?:§.|\\W)*?)TROPHY FROG! (?:§.)*You caught (?:an? )?(?:§.)*(?<displayName>[\\w -]+?) (?:§.)*(?<displayRarity>BRONZE|SILVER|GOLD|DIAMOND)(?:§.)*!",
    )

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        val [displayName, displayRarity] = trophyFrogPattern.matchMatcher(event.message) {
            group("displayName") to group("displayRarity")
        } ?: return

        val frog = TrophyFrog.getByDisplayNameOrNull(displayName.removeColor()) ?: return
        val rarity = TrophyRarity.getByName(displayRarity.lowercase().removeColor()) ?: return

        val trophyFrogs = TrophyFrogManager.caughtTrophyFrogs ?: return
        val counts = trophyFrogs.getOrPut(frog, ::enumMapOf)
        val amount = counts.addOrPut(rarity, 1)
        TrophyFrogCaughtEvent(TrophyFrog.Type.of(frog), rarity).post()

        if (shouldBlock(rarity, amount)) {
            event.blockedReason = "low_trophy_frog"
            return
        }

        if (config.duplicateHider) event.chatLineId = (frog.name + rarity).hashCode()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Modify) {
        val [prefix, displayName, displayRarity] = trophyFrogPattern.matchMatcher(event.message) {
            Triple(group("prefix"), group("displayName"), group("displayRarity"))
        } ?: return

        val frog = TrophyFrog.getByDisplayNameOrNull(displayName.removeColor()) ?: return
        val rarity = TrophyRarity.getByName(displayRarity.lowercase().removeColor()) ?: return

        val trophyFrogs = TrophyFrogManager.caughtTrophyFrogs ?: return
        val counts = trophyFrogs.getOrPut(frog, ::enumMapOf)
        val amount = counts[rarity] ?: 1

        val coloredName = frog.coloredName
        val rarityDisplay = "${rarity.formatCode}§l${rarity.name}"

        if (config.goldAlert && rarity == GOLD) {
            sendTitle(coloredName, rarityDisplay, amount)
            if (config.playSound) SoundUtils.playBeepSound()
        }

        if (config.diamondAlert && rarity == DIAMOND) {
            sendTitle(coloredName, rarityDisplay, amount)
            if (config.playSound) SoundUtils.playBeepSound()
        }

        val edited = if (config.enabled) {
            val designFormat = when (config.design) {
                STYLE_1 -> if (amount == 1) "§c§lFIRST §r$rarityDisplay $coloredName"
                else "§7$amount${amount.ordinal()} §r$rarityDisplay $coloredName"

                STYLE_2 -> "§bYou caught a $coloredName $rarityDisplay§b. §7(${amount.addSeparators()})"
                else -> "§bYou caught your ${amount.addSeparators()}${amount.ordinal()} $rarityDisplay $coloredName§b."
            }
            "${prefix}TROPHY FROG! §r$designFormat".asComponent()
        } else event.chatComponent.copy()

        if (config.totalAmount) {
            val total = counts.sumAllValues()
            edited.append(" §7(${total.addSeparators()}${total.ordinal()} total)")
        }

        if (config.tooltip) {
            TrophyFrogApi.getTooltip(frog)?.let {
                edited.toFlatList(it)
            }
        }

        event.replaceComponent(edited, "TROPHY_FROG")
    }

    private fun sendTitle(displayName: String, displayRarity: String, amount: Int) {
        TitleManager.sendTitle("$displayName $displayRarity §8$amount§c!")
    }

    private fun shouldBlock(rarity: TrophyRarity, amount: Int) =
        config.bronzeHider &&
            rarity == BRONZE &&
            amount != 1 ||
            config.silverHider &&
            rarity == SILVER &&
            amount != 1
}
