package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.fishing.TrophyFishCaughtEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFishManager.getTooltipStyle
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ComponentMatcherUtils.matchStyledMatcher
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatIntOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.ordinal
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.bold
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.copyIfNeeded
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component

@SkyHanniModule
object TrophyFishMessages {
    private val config get() = SkyHanniMod.feature.fishing.trophyFishing.chatMessages

    /**
     * REGEX-TEST:  TROPHY FISH! You caught a Lavahorse GOLD!
     * REGEX-TEST:  TROPHY FISH! You caught a Soul Fish BRONZE!
     * REGEX-TEST:  TROPHY FISH! You caught a Mana Ray BRONZE!
     * REGEX-TEST:  TROPHY FISH! You caught a Blobfish SILVER!
     * REGEX-TEST:  TROPHY FISH! You caught a Golden Fish SILVER!
     * REGEX-TEST:  TROPHY FISH! You caught a Lavahorse BRONZE x2!
     * REGEX-TEST:  TROPHY FISH! You caught Blobfish DIAMOND!
     */
    @Suppress("MaxLineLength")
    val trophyFishPattern by RepoPattern.pattern(
        "fishing.trophy.trophyfish.colorless",
        "${SkyblockStat.TROPHY_CHANCE.hypixelIcon} TROPHY FISH! You caught(?: an?)? (?<displayName>[\\w -]+?) (?<displayRarity>[A-Z]+)(?: x(?<amount>\\d+))?!",
    )

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        val [displayName, displayRarity, amountCaught] = trophyFishPattern.matchMatcher(event.cleanMessage) {
            val displayName = group("displayName")
            val displayRarity = group("displayRarity")
            val amount = groupOrNull("amount")?.formatIntOrNull() ?: 1
            Triple(displayName, displayRarity, amount)
        } ?: return

        val internalName = TrophyFishApi.getInternalName(displayName)
        val rarity = TrophyRarity.getByName(displayRarity) ?: return

        val trophyFishes = TrophyFishManager.fish ?: return
        val trophyFishCounts = trophyFishes.getOrPut(internalName) { mutableMapOf() }
        val isFirstCatch = trophyFishCounts[rarity].let { it == null || it == 0 }
        trophyFishCounts.addOrPut(rarity, amountCaught)
        TrophyFishCaughtEvent(internalName, rarity, amountCaught).post()

        if (!isFirstCatch) {
            val hideLowRarity = when (rarity) {
                BRONZE -> config.bronzeHider
                SILVER -> config.silverHider
                else -> false
            }
            if (hideLowRarity) {
                event.blockedReason = "low_trophy_fish"
                return
            }
        }

        if (config.duplicateHider) event.chatLineId = (internalName + rarity).hashCode()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Modify) {
        val [displayNameSpan, displayRaritySpan, amountCaught] = trophyFishPattern.matchStyledMatcher(event.chatComponent) {
            val displayName = groupOrThrow("displayName")
            val displayRarity = groupOrThrow("displayRarity")
            val amount = group("amount")?.getText()?.formatIntOrNull() ?: 1
            Triple(displayName, displayRarity, amount)
        } ?: return

        val internalName = TrophyFishApi.getInternalName(displayNameSpan.getText())
        val rarity = TrophyRarity.getByName(displayRaritySpan.getText()) ?: return

        val displayName = displayNameSpan.getText().asComponent {
            style = displayNameSpan.sampleStyleAtStart().withObfuscated(false)
        }
        val displayRarity = displayRaritySpan.intoComponent()

        val trophyFishes = TrophyFishManager.fish ?: return
        val trophyFishCounts = trophyFishes.getOrPut(internalName) { mutableMapOf() }
        val totalCaught = trophyFishCounts[rarity] ?: amountCaught

        val alert = when (rarity) {
            GOLD -> config.goldAlert
            DIAMOND -> config.diamondAlert
            else -> false
        }
        if (alert) {
            sendTitle(displayName, displayRarity, totalCaught)
            if (config.playSound) SoundUtils.playBeepSound()
        }

        var edited = if (config.enabled) {
            val designFormat = when (config.design) {
                STYLE_1 -> createStyle1(displayName, displayRarity, totalCaught, amountCaught)
                STYLE_2 -> createStyle2(displayName, displayRarity, totalCaught, amountCaught)
                STYLE_3 -> createStyle3(displayName, displayRarity, totalCaught, amountCaught)
            }
            componentBuilder {
                append(SkyblockStat.TROPHY_CHANCE.icon)
                appendWithColor(" TROPHY FISH! ", ChatFormatting.GOLD) {
                    bold = true
                }
                append(designFormat)
            }
        } else event.chatComponent.copy()

        // This is the total amount of this trophy fish across all rarities
        if (config.totalAmount) {
            val total = trophyFishCounts.sumAllValues()
            edited = componentBuilder {
                append(edited)
                append(" ")
                appendWithColor("(${total.addSeparators()}${total.ordinal()} total)", ChatFormatting.GRAY)
            }
        }

        if (config.tooltip) getTooltipStyle(internalName)?.let { edited = edited.copyIfNeeded().withStyle(it::applyTo) }

        event.replaceComponent(edited, "TROPHY_FISH")
    }

    private fun createStyle1(
        displayName: Component,
        displayRarity: Component,
        totalCaught: Int,
        amountCaught: Int,
    ): Component = if (totalCaught == amountCaught) componentBuilder {
        appendWithColor("FIRST", ChatFormatting.RED) {
            bold = true
        }
        append(" ")
        append(displayRarity)
        append(" ")
        append(displayName)
        if (amountCaught > 1) {
            appendWithColor(" x${amountCaught.addSeparators()}", ChatFormatting.GRAY)
        }
    } else componentBuilder {
        appendWithColor(totalCaught.toString(), ChatFormatting.GRAY)
        appendWithColor(totalCaught.ordinal(), ChatFormatting.GRAY)
        append(" ")
        append(displayRarity)
        append(" ")
        append(displayName)
        if (amountCaught > 1) {
            appendWithColor(" x${amountCaught.addSeparators()}", ChatFormatting.GRAY)
        }
    }

    private fun createStyle2(
        displayName: Component,
        displayRarity: Component,
        totalCaught: Int,
        amountCaught: Int,
    ): Component = componentBuilder {
        appendWithColor("You caught a", ChatFormatting.AQUA)
        append(" ")
        append(displayName)
        if (amountCaught > 1) {
            appendWithColor(" x${amountCaught.addSeparators()}", ChatFormatting.GRAY)
        }
        append(" ")
        append(displayRarity)
        appendWithColor(".", ChatFormatting.AQUA)
        if (totalCaught > 1) {
            appendWithColor(" (${totalCaught.addSeparators()})", ChatFormatting.GRAY)
        }
    }

    private fun createStyle3(
        displayName: Component,
        displayRarity: Component,
        totalCaught: Int,
        amountCaught: Int,
    ): Component = componentBuilder {
        appendWithColor("You caught your", ChatFormatting.AQUA)
        append(" ")
        appendWithColor(totalCaught.addSeparators(), ChatFormatting.AQUA)
        appendWithColor(totalCaught.ordinal(), ChatFormatting.AQUA)
        append(" ")
        append(displayRarity)
        append(" ")
        append(displayName)
        if (amountCaught > 1) {
            appendWithColor(" x${amountCaught.addSeparators()}", ChatFormatting.GRAY)
        }
        appendWithColor(".", ChatFormatting.AQUA)
    }

    private fun sendTitle(displayName: Component, displayRarity: Component, amount: Int) {
        val legacyDisplayName = displayName.formattedTextCompatLeadingWhiteLessResets()
        val legacyDisplayRarity = displayRarity.formattedTextCompatLeadingWhiteLessResets()
        val text = "$legacyDisplayName $legacyDisplayRarity §8$amount§c!"
        // TODO: TitleManager with Component support
        TitleManager.sendTitle(text)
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
