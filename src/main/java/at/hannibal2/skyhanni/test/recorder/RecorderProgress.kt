package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.menu.MenuReader
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.text

@SkyHanniModule
object RecorderProgress {

    private const val BAR_WIDTH = 160
    private const val BAR_HEIGHT = 7
    private const val IDLE_BAR_HEIGHT = 4
    private const val LINE_SPACING = 2

    private val config get() = DevApi.config.devTool.recorder
    private val idleColor = LorenzColor.GRAY.toColor()

    private var display: Renderable? = null
    private var trackedId: String? = null
    private var currentVariant: String? = null
    private var doneVariants: Set<String> = emptySet()

    @HandleEvent
    private fun onSecondPassed() {
        val recording = SubjectRecorder.recording
        if (recording == null) {
            display = null
            trackedId = null
            return
        }
        val done = SubjectStatus.doneVariants(recording.item, recording.classification)
        if (recording.item.internalName == trackedId) announce(recording, done)
        trackedId = recording.item.internalName
        currentVariant = recording.subject.variant
        doneVariants = done
        display = build(recording)
    }

    @HandleEvent
    private fun onGuiRenderOverlay() {
        display?.let { config.progressPosition.renderRenderable(it, posLabel = "Recorder Progress") }
    }

    @HandleEvent
    private fun onBackgroundDrawn(event: GuiContainerEvent.BackgroundDrawnEvent) {
        if (display == null) return
        val items = MenuReader.current?.items ?: return
        for (slot in event.container.slots) {
            val entry = items[slot.index]?.recorded ?: continue
            if (SkinRecordType.isVariantEntry(entry)) slot.highlight(variantColor(entry.cleanName))
        }
    }

    private fun variantColor(variant: String): LorenzColor = when (variant) {
        in doneVariants -> LorenzColor.GREEN
        currentVariant -> LorenzColor.YELLOW
        else -> LorenzColor.RED
    }

    private fun announce(recording: SubjectRecorder.Recording, done: Set<String>) {
        val finished = done - doneVariants
        if (finished.isEmpty()) return
        val total = recording.classification.variantCount
        val text = if (done.size >= total) "§a${recording.item.cleanName} is fully recorded"
        else "§a${finished.joinToString()} recorded §7${done.size}/$total"
        TitleManager.sendTitle(text)
        ChatUtils.chat(text)
    }

    private fun build(recording: SubjectRecorder.Recording): Renderable {
        val subject = recording.subject
        val total = recording.classification.variantCount
        val sure = if (subject.variant in doneVariants) 1.0 else subject.sure
        val lines = buildList {
            add(Renderable.text("§e§lRecording §f${recording.item.cleanName}"))
            add(Renderable.text("${variantLabel(subject.variant)} ${variantState(subject, sure)}"))
            add(Renderable.progressBar(sure, width = BAR_WIDTH, height = BAR_HEIGHT))
            if (total > 1) {
                add(Renderable.text("§7Variants §f${doneVariants.size}§7/§f$total"))
                add(Renderable.progressBar(doneVariants.size.toDouble() / total, width = BAR_WIDTH, height = BAR_HEIGHT))
            }
            if (doneVariants.size >= total) add(Renderable.text("§a§lFULLY RECORDED"))
            for (idle in SubjectRecorder.idleSubjects()) addAll(idleLines(SubjectRecorder.nameOf(idle), idle))
        }
        return Renderable.vertical(lines, spacing = LINE_SPACING)
    }

    private fun idleLines(name: String, subject: RecordSubject): List<Renderable> {
        val sure = subject.sure
        val variant = if (subject.variant == RecordSubject.NO_VARIANT) "" else " ${subject.variant}"
        return listOf(
            Renderable.text("§8$name$variant ${SubjectStatus.percent(sure)}"),
            Renderable.progressBar(sure, startColor = idleColor, endColor = idleColor, width = BAR_WIDTH, height = IDLE_BAR_HEIGHT),
        )
    }

    private fun variantLabel(variant: String): String =
        if (variant == RecordSubject.NO_VARIANT) "§7Animation" else "§7Variant §b$variant"

    private fun variantState(subject: RecordSubject, sure: Double): String {
        val frames = "§f${subject.frameCount}§7 frames"
        return if (sure >= 1.0) "$frames §a§lDONE" else "$frames §f${SubjectStatus.percent(sure)}"
    }
}
