package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.data.menu.RecordedItem
import kotlin.math.roundToInt

object SubjectStatus {

    private const val PERCENT = 100

    private class Known(val session: List<RecordSubject>, disk: List<RecordSubject>) {
        private val all = session + disk
        val doneVariants = all.filter { it.complete }.mapTo(mutableSetOf()) { it.variant }
        val bestPerVariant get() = all.groupBy { it.variant }.values.map { same -> same.maxBy { it.sure } }
    }

    private fun known(item: RecordedItem, classification: Classification): Known {
        val id = item.internalName ?: return Known(emptyList(), emptyList())
        val type = classification.type.name
        val group = classification.group
        val disk = SkyHanniMod.recorderStorage.subjects.values.filter { it.type == type && it.group == group && it.id == id }
        return Known(SubjectRecorder.sessionSubjects(type, group, id), disk)
    }

    fun percent(sure: Double): String = "${(sure * PERCENT).roundToInt()}%"

    fun doneVariants(item: RecordedItem, classification: Classification): Set<String> = known(item, classification).doneVariants

    fun isMissing(item: RecordedItem, classification: Classification): Boolean =
        doneVariants(item, classification).size < classification.variantCount

    fun summary(item: RecordedItem, classification: Classification): String {
        val known = known(item, classification)
        val done = known.doneVariants.size
        val color = when {
            done >= classification.variantCount -> "§a"
            known.session.isNotEmpty() || done > 0 -> "§e"
            else -> "§c"
        }
        val running = known.session.minOfOrNull { it.sure }?.let { " §7${percent(it)}" }.orEmpty()
        return "$color$done§7/§f${classification.variantCount}$running"
    }

    fun variants(item: RecordedItem, classification: Classification): List<VariantStatus> =
        known(item, classification).bestPerVariant.map { VariantStatus(it.variant, it.sure) { SubjectRecorder.preview(it) } }
}
