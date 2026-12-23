package at.hannibal2.skyhanni.features.misc.customtodos

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.ScoreboardUpdateEvent
import at.hannibal2.skyhanni.events.TabListUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import net.minecraft.world.item.Items

// Taken and modified from Not Enough Updates https://github.com/NotEnoughUpdates/NotEnoughUpdates
@SkyHanniModule
object CustomTodosGui {

    private val todos get() = SkyHanniMod.customTodos.customTodos

    private val config get() = SkyHanniMod.feature.misc.customTodos

    @Suppress("ReturnCount")
    private fun matchString(todo: CustomTodo, text: String): MatchType {
        if (!todo.isValid()) return MatchType.NO_MATCH
        val cleanedText = if (todo.ignoreColorCodes) text.removeColor() else text

        when (todo.triggerMatcher) {
            CustomTodo.TriggerMatcher.REGEX -> {
                if (cleanedText.matches(todo.getRegex() ?: return MatchType.NO_MATCH)) return MatchType.MATCH
                if (cleanedText.matches(todo.getAntiTriggerRegex() ?: return MatchType.NO_MATCH)) return MatchType.ANTI_MATCH
            }

            CustomTodo.TriggerMatcher.STARTS_WITH -> {
                if (cleanedText.startsWith(todo.trigger)) return MatchType.MATCH
                if (todo.antiTrigger.isNotBlank() && cleanedText.startsWith(todo.antiTrigger)) return MatchType.ANTI_MATCH
            }

            CustomTodo.TriggerMatcher.CONTAINS -> {
                if (cleanedText.contains(todo.trigger)) return MatchType.MATCH
                if (todo.antiTrigger.isNotBlank() && cleanedText.contains(todo.antiTrigger)) return MatchType.ANTI_MATCH
            }

            CustomTodo.TriggerMatcher.EQUALS -> {
                if (cleanedText == todo.trigger) return MatchType.MATCH
                if (todo.antiTrigger.isNotBlank() && cleanedText == todo.antiTrigger) return MatchType.ANTI_MATCH
            }
        }
        return MatchType.NO_MATCH
    }

    private inline fun updateTodos(update: (CustomTodo) -> Boolean) {
        val changed = todos.fold(false) { changed, todo ->
            update(todo) || changed
        }
        if (changed) CustomTodos.save()
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onTabListUpdate(event: TabListUpdateEvent) {
        updateTodos { todo ->
            if (todo.triggerTarget != CustomTodo.TriggerTarget.TAB_LIST) return@updateTodos false
            event.tabList.fold(false) { changed, line ->
                val matched = matchString(todo, line.formattedTextCompat()) == MatchType.MATCH
                val updated = matched && todo.setDoneNow()
                updated || changed
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onScoreboardUpdate(event: ScoreboardUpdateEvent) {
        updateTodos { todo ->
            if (todo.triggerTarget != CustomTodo.TriggerTarget.SIDEBAR) return@updateTodos false
            event.new.fold(false) { changed, line ->
                val matched = matchString(todo, line) == MatchType.MATCH
                val updated = matched && todo.setDoneNow()
                updated || changed
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onActionBarUpdate(event: ActionBarUpdateEvent) {
        updateTodos { todo ->
            if (todo.triggerTarget != CustomTodo.TriggerTarget.ACTION_BAR) return@updateTodos false
            when (matchString(todo, event.actionBar)) {
                MatchType.MATCH -> todo.setDoneNow()
                MatchType.ANTI_MATCH -> todo.antiTriggered()
                else -> false
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        updateTodos { todo ->
            if (todo.triggerTarget != CustomTodo.TriggerTarget.CHAT) return@updateTodos false
            when (matchString(todo, event.message)) {
                MatchType.MATCH -> todo.setDoneNow()
                MatchType.ANTI_MATCH -> todo.antiTriggered()
                else -> false
            }
        }
    }

    @HandleEvent
    fun onRender(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!config.enabled) return
        if (todos.isEmpty()) return
        val display = mutableListOf<Renderable>()
        for ((index, todo) in todos.withIndex()) {
            val renderable: Renderable
            try {
                renderable = todo.getRenderable() ?: continue
            } catch (e: Exception) {
                continue
            }
            if (config.separateGuis) {
                todo.position.renderRenderable(renderable, posLabel = "${todo.label} $index")
            } else {
                display.add(renderable)
            }
        }
        if (!config.separateGuis) {
            config.position.renderRenderables(display, posLabel = "Custom Todo Display")
        }
    }

    fun parseItem(icon: String): SafeItemStack {
        if (icon.isEmpty()) return SafeItemStack(Items.PAINTING)
        return NeuInternalName.fromItemName(icon).getItemStack()
    }

    private enum class MatchType {
        MATCH,
        NO_MATCH,
        ANTI_MATCH,
    }
}
