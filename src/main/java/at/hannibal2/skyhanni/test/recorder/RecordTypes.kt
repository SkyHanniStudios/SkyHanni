package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.SkinVariantAxis
import at.hannibal2.skyhanni.utils.StringUtils.allLettersFirstUppercase
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

/**
 * What a record type found in an item. A skin has either a world [axis], [selectable] variants from its preview menu, or neither.
 */
class Classification(
    val type: RecordType,
    val group: String,
    val axis: SkinVariantAxis? = null,
    val selectable: Boolean = false,
    val variantCount: Int = 1,
    val distinctFrames: Boolean = false,
    val particles: Boolean = false,
) {
    val kind: String get() = group.allLettersFirstUppercase()
}

class VariantStatus(val name: String, val sure: Double, preview: () -> Renderable?) {
    val preview: Renderable? by lazy(preview)
}

interface RecordType {
    val name: String
    fun classify(item: RecordedItem): Classification?
}

@KSerializable
data class RecordedFrame(val texture: String, val ticks: Int)

@KSerializable
data class RecordedPart(val frames: List<RecordedFrame>, val loops: Int, val sure: Double)

/**
 * One particle effect seen at a subject. [position] is relative to the entity, [perBurst] packets arrive every [intervalTicks].
 */
@KSerializable
data class RecordedParticle(
    val type: String,
    val position: List<Double>,
    val count: Int,
    val speed: List<Float>,
    val spread: List<Double>,
    val perBurst: Int = 0,
    val intervalTicks: Int = 0,
)

/**
 * One thing with one set of frames per part. The variant belongs to the subject, frames carry none.
 */
@KSerializable
data class RecordSubject(
    val type: String,
    val group: String,
    val id: String,
    val variant: String,
    val parts: List<RecordedPart>,
    val particles: List<RecordedParticle> = emptyList(),
) : Comparable<RecordSubject> {
    val key: String get() = key(type, group, id, variant)
    val sure: Double get() = parts.minOfOrNull { it.sure } ?: 0.0
    val frameCount: Int get() = parts.sumOf { it.frames.size }
    val complete: Boolean get() = parts.isNotEmpty() && parts.all { it.frames.isNotEmpty() } && sure >= 1.0

    override fun compareTo(other: RecordSubject): Int = compareValuesBy(this, other, { it.sure }, { it.frameCount })

    companion object {
        const val NO_VARIANT = "NONE"

        fun key(type: String, group: String, id: String, variant: String): String = "$type/$group/$id/$variant"
    }
}

@SkyHanniModule
object RecordTypes {
    val patternGroup = RepoPattern.group("recorder")

    private val types: List<RecordType> by lazy { listOf(SkinRecordType, DyeRecordType) }

    fun classify(item: RecordedItem): Classification? = types.firstNotNullOfOrNull { it.classify(item) }
}
