package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.find

@SkyHanniModule
object DyeRecordType : RecordType {

    private val patternGroup = RecordTypes.patternGroup.group("dye")

    /**
     * REGEX-TEST: DYE_HELLEBORE
     */
    private val idPattern by patternGroup.pattern(
        "id",
        "DYE_.+",
    )
    /**
     * REGEX-TEST: Animates the color of an armor piece between <#E20F99>#E20F99 and <#E3179D>#E3179D!
     */
    private val colorsPattern by patternGroup.pattern(
        "lore.colors",
        "color of an armor piece between (?:<#\\w{6}>)?#(?<from>[0-9A-Fa-f]{6}) and (?:<#\\w{6}>)?#(?<to>[0-9A-Fa-f]{6})",
    )
    private val particlesPattern by patternGroup.pattern(
        "lore.particles",
        "special particle effect",
    )

    override val name = "DYE"

    override fun classify(item: RecordedItem): Classification? {
        if (!idPattern.find(item.internalName) || !colorsPattern.find(item.cleanLore)) return null
        return Classification(this, name, distinctFrames = true, particles = particlesPattern.find(item.cleanLore))
    }
}
