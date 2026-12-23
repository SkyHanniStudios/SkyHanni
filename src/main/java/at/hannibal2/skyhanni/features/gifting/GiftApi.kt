package at.hannibal2.skyhanni.features.gifting

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ItemInHandChangeEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object GiftApi {

    private val patternGroup = RepoPattern.group("event.winter.giftapi")

    @RegexTest(
        "WHITE_GIFT",
        "RED_GIFT",
        "GREEN_GIFT",
    )
    private val giftNamePattern by patternGroup.pattern(
        "giftname",
        "(?:WHITE|RED|GREEN)_GIFT\$",
    )

    private var holdingGift = false

    fun isHoldingGift() = SkyBlockUtils.inSkyBlock && holdingGift

    @HandleEvent
    fun onWorldChange() {
        holdingGift = false
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onItemInHandChange(event: ItemInHandChangeEvent) {
        holdingGift = giftNamePattern.matches(event.newItem.asString())
    }
}
