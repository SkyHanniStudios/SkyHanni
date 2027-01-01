package at.hannibal2.skyhanni.test.command.record

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.config.commands.brigadier.LiteralCommandBuilder
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

/**
 * Abstract class for commands that record specific events in the game.
 *
 * @param T The type of event to record, which must extend [SkyHanniEvent].
 * @param K The type of identifier used to categorize the recorded events. Ideally, if possible, this should be an enum.
 * @param onlyOnSkyblock If true, the command will only work in SkyBlock.
 * @param commonName The singular name of the recorded event, used for command naming and display. (e.g., "sound", "particle").
 * @param commonNamePlural The plural name of the recorded event, used for command naming and display.
 *  Defaults to `commonName + "s"` (e.g., "sounds", "particles").
 */
abstract class RecordEventCommand<T : SkyHanniEvent, K>(
    onlyOnSkyblock: Boolean = true,
    commonName: String,
    commonNamePlural: String = StringUtils.pluralize(2, commonName),
) : RecordCommand(onlyOnSkyblock, commonName, commonNamePlural) {
    private data class RecordedEvent<T>(
        val event: T,
        val time: SimpleTimeMark = SimpleTimeMark.now(),
    )

    protected abstract val registerIgnoreBlock: LiteralCommandBuilder.() -> Unit

    internal abstract fun T.formatForDisplay(): Renderable
    internal abstract fun T.shouldAcceptRecordableEvent(): Boolean
    internal abstract fun T.getTypeIdentifier(): K

    private val ignoredTypes: MutableList<K> = mutableListOf()
    private val recordedEvent = ConcurrentLinkedDeque<RecordedEvent<T>>()
    private val listeners = CopyOnWriteArrayList<(T) -> Unit>()

    override val aliases get() = listOf("shtrack$commonNamePlural")
    override val recordedCount get() = recordedEvent.size

    fun addListener(listener: (T) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (T) -> Unit) {
        listeners -= listener
    }

    protected fun handleIgnorable(ignorable: K) = if (ignorable in ignoredTypes) {
        ignoredTypes.remove(ignorable)
        ChatUtils.chat("§cRemoved $commonName §e$ignorable §cfrom the ignore list")
    } else {
        ignoredTypes.add(ignorable)
        ChatUtils.chat("§aAdded $commonName §e$ignorable §ato the ignore list")
    }

    protected fun onRecordableEvent(event: T) {
        if (!isActive && listeners.isEmpty()) return
        if (event.getTypeIdentifier() in ignoredTypes || !event.shouldAcceptRecordableEvent()) return
        listeners.forEach { it(event) }
        if (isActive) recordedEvent.addFirst(RecordedEvent(event))
    }

    /**
     * Called during the tick update with events within the recency window.
     * Override to perform extension-specific tick processing.
     *
     * @param recent The list of recent events within the recency window.
     */
    protected open fun onTickExtensions(recent: List<T>) {}

    override fun onRecordingStart() = recordedEvent.clear()

    override fun onRecordingEnd() = recordedEvent.clear()

    override fun buildDisplay(): List<Renderable> {
        val cutoff = SimpleTimeMark.now() - config.recencyWindow.seconds
        val recent = recordedEvent.takeWhile { it.time > cutoff }
        onTickExtensions(recent.map { it.event })
        return recent.take(config.maxListLength).reversed().map { (event) -> event.formatForDisplay() }
    }

    override fun export(): String = recordedEvent.reversed().joinToString("\n") {
        val cancelFormat = if (it.event.isCancelled) "❌" else "✅"
        "Time: ${it.time.passedSince().inWholeMilliseconds} $cancelFormat ${it.event}"
    }

    override fun LiteralCommandBuilder.registerExtras() {
        literal("ignore") {
            registerIgnoreBlock()
            literalCallback("list") {
                val message = if (ignoredTypes.isEmpty()) "§cNo §eignored $commonName types"
                else "§aIgnored $commonName §etypes:\n§e${ignoredTypes.joinToString(", ")}"
                ChatUtils.chat(message, replaceSameMessage = true)
            }
            literalCallback("clear") {
                ignoredTypes.clear()
                ChatUtils.chat("§aCleared all ignored $commonName types", replaceSameMessage = true)
            }
            callback {
                ChatUtils.chat("§cSpecify a $commonName type to ignore", replaceSameMessage = true)
            }
        }
    }
}
