package at.hannibal2.skyhanni.test.command

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.extraAttributes
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.ItemUtils.getReadableNBTDump
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getMinecraftId
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets

@SkyHanniModule
object CopyItemCommand {

    private fun command() {
        val itemStack = InventoryUtils.getItemInHand()
        if (itemStack == null) {
            ChatUtils.userError("No item in hand!")
            return
        }
        copyItemToClipboard(itemStack)
    }

    fun copyItemToClipboard(itemStack: SafeItemStack) {
        val string = getItemInfo(itemStack, itemStack.getInternalName()).joinToString("\n")
        OSUtils.copyToClipboard(string)
        ChatUtils.chat("Item info copied into the clipboard!")
    }

    /**
     * [internalName] is a parameter because resolving it can depend on the currently open menu.
     * [skipEmpty] leaves out everything that has no value, only the minecraft id is always present.
     * [shortenByteArrays] shows only the size of byte arrays in the attributes.
     */
    fun getItemInfo(
        itemStack: SafeItemStack,
        internalName: NeuInternalName,
        skipEmpty: Boolean = false,
    ): List<String> = buildList {
        if (!skipEmpty || internalName != NeuInternalName.NONE) add("internal name: " + internalName.asString())
        val displayName = itemStack.hoverName.formattedTextCompatLeadingWhiteLessResets()
        if (!skipEmpty || displayName.isNotEmpty()) add("display name: '$displayName'")
        add("minecraft id: '" + itemStack.getMinecraftId() + "'")
        // getLore() drops a leading white colour code
        val lore = itemStack.getLoreComponent().map { it.formattedTextCompatLeadingWhiteLessResets() }
        if (!skipEmpty || lore.isNotEmpty()) add("lore:")
        for (line in lore) {
            add(" '$line'")
        }
        if (!skipEmpty) add("")
        val attributes = itemStack.extraAttributes.getReadableNBTDump()
        if (attributes.isNotEmpty()) {
            add("getTagCompound")
            addAll(attributes)
        } else if (!skipEmpty) {
            add("no tag compound")
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shcopyitem") {
            description = "Copies information about the item in hand to the clipboard"
            category = CommandCategory.DEVELOPER_DEBUG
            callback { command() }
        }
    }
}
