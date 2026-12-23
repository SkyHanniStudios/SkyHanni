package at.hannibal2.skyhanni.features.pets

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.entity.EntityNameTagRenderEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.PetUtils
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrEmpty
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object PetNametag {

    private val config get() = SkyHanniMod.feature.misc.pets.nametag

    @RegexTest(
        "§8[§7Lv99§8] §6Ammonite",
        "§8[§7Lv100§8] §dEndermite§5 ✦",
    )
    private val petNametagPattern by RepoPattern.pattern(
        "pet.nametag",
        "(?<start>§8\\[§7Lv(?<lvl>\\d+)§8]) (?<rarity>§.)(?<pet>[\\w\\s-]+)(?<skin>§. ✦)?",
    )

    @HandleEvent
    private fun onEntityNameTagRender(event: EntityNameTagRenderEvent<ArmorStand>) {
        if (!isEnabled()) return

        val standName: String = event.chatComponent.formattedTextCompatLessResets()

        petNametagPattern.matchMatcher(standName) {
            val start = group("start")
            val lvl = group("lvl").formatInt()
            val rarity = group("rarity")
            val pet = group("pet")
            val skin = groupOrEmpty("skin")

            val hideLevel = config.hidePetLevel
            val hideMaxLevel = config.hideMaxPetLevel && isMaxLevel(pet, rarity, lvl)

            val text = buildString {
                if (!hideLevel && !hideMaxLevel) {
                    append(start)
                }
                append(rarity + pet + skin)
            }

            event.chatComponent = text.asComponent()
        }
    }

    private fun isMaxLevel(petName: String, rarityColorCode: String, level: Int): Boolean {
        val rarity = LorenzRarity.getByColorCode(rarityColorCode[1]) ?: return false
        val petInternalName = PetUtils.petWithRarityToInternalName(petName.trim(), rarity)
        return level >= PetUtils.getMaxLevel(petInternalName)
    }

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && (config.hidePetLevel || config.hideMaxPetLevel)
}
