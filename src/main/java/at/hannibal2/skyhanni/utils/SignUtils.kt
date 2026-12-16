package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.unformattedTextCompat
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen
import net.minecraft.client.gui.screens.inventory.SignEditScreen
import net.minecraft.network.chat.Component

object SignUtils {
    fun setTextIntoSign(text: String, line: Int = 0) {
        val gui = MinecraftCompat.screen
        if (gui !is AbstractSignEditScreen) return
        gui.setLine(line, text)
    }

    //? if < 26.4 {
    /*private fun AbstractSignEditScreen.setLine(index: Int, newText: String) {
        val oldRow = line
        line = index
        setMessage(newText)
        line = oldRow
    }*/
    //? } else {
    private fun AbstractSignEditScreen.setLine(index: Int, newText: String) {
        signLines[index].value = newText
    }
    //? }

    private fun SignEditScreen.getSignLines(): List<String> {
        return (this as AbstractSignEditScreen).signText.map { it.unformattedTextCompat().removeColor() }
    }

    fun SignEditScreen.isRancherSign(): Boolean {
        val signText = getSignLines().takeIfNotEmpty() ?: return false
        // one of the signs say "Set your Garden's" but because its too long (on 1.8) the word garden doesn't get rendered
        return signText[1] == "^^^^^^" && signText[2].startsWith("Set your") && signText[3].endsWith("speed cap!")
    }

    fun SignEditScreen.isMousematSign(): Boolean {
        val signText = getSignLines().takeIfNotEmpty() ?: return false
        return signText[1] == "Set Yaw Above!" && signText[2] == "Set Pitch Below!"
    }

    fun SignEditScreen.isBazaarSign(): Boolean {
        val signText = getSignLines().takeIfNotEmpty() ?: return false
        if (signText[1] == "^^^^^^^^^^^^^^^" && signText[2] == "Enter amount" && signText[3] == "to order") return true // Bazaar buy
        if (signText[1] == "^^^^^^^^^^^^^^^" && signText[2] == "Enter amount" && signText[3] == "to sell") return true // Bazaar sell
        return false
    }

    fun SignEditScreen.isSupercraftAmountSetSign(): Boolean {
        val signText = getSignLines().takeIfNotEmpty() ?: return false
        return signText[1] == "^^^^^^" && signText[2] == "Enter amount" && signText[3] == "of crafts"
    }

    fun SignEditScreen.isGardenSign(): Boolean {
        return isRancherSign() || isMousematSign()
    }

    fun SignEditScreen.isPlayerElectionSign(): Boolean {
        val signText = getSignLines().takeIfNotEmpty() ?: return false
        return signText[2] == "Cast your" && signText[3] == "vote"
    }

    private val AbstractSignEditScreen.signText: Array<Component>
        get() = this.text.messages
}
