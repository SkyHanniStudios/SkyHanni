package at.hannibal2.skyhanni.features.fishing.trophyfrog

import at.hannibal2.skyhanni.utils.compat.defaultStyleConstructor
import at.hannibal2.skyhanni.utils.compat.setHoverShowText
import net.minecraft.network.chat.Style

object TrophyFrogApi {

    fun hoverInfo(frog: TrophyFrog): String? = TrophyFrogManager.caughtTrophyFrogs?.get(frog)?.let(frog::hoverInfo)

    fun getTooltip(frog: TrophyFrog): Style? = hoverInfo(frog)?.let { defaultStyleConstructor.setHoverShowText(it) }
}
