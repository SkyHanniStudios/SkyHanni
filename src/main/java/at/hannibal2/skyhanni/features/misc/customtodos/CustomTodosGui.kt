package at.hannibal2.skyhanni.features.misc.customtodos

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.ScoreboardUpdateEvent
import at.hannibal2.skyhanni.events.TabListUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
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

    @Suppress("ReturnCount", "CyclomaticComplexMethod")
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
        var changed = false
        for (todo in todos) {
            try {
                if (update(todo)) changed = true
            } catch (e: Exception) {
                ErrorManager.logErrorWithData(
                    e, "Failed to update todo: '${todo.label}'",
                    "todo" to todo,
                )
            }
        }
        if (changed) CustomTodos.save()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onTabListUpdate(event: TabListUpdateEvent) {
        updateTodos { todo ->
            if (todo.triggerTarget != TAB_LIST) return@updateTodos false
            event.tabList.fold(false) { changed, line ->
                val matched = matchString(todo, line.formattedTextCompat()) == MATCH
                val updated = matched && todo.setDoneNow()
                updated || changed
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onScoreboardUpdate(event: ScoreboardUpdateEvent) {
        updateTodos { todo ->
            if (todo.triggerTarget != SIDEBAR) return@updateTodos false
            event.new.fold(false) { changed, line ->
                val matched = matchString(todo, line) == MATCH
                val updated = matched && todo.setDoneNow()
                updated || changed
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onActionBarUpdate(event: ActionBarUpdateEvent) {
        updateTodos { todo ->
            if (todo.triggerTarget != ACTION_BAR) return@updateTodos false
            when (matchString(todo, event.actionBar)) {
                MATCH -> todo.setDoneNow()
                ANTI_MATCH -> todo.antiTriggered()
                else -> false
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        updateTodos { todo ->
            if (todo.triggerTarget != CHAT) return@updateTodos false
            when (matchString(todo, event.message)) {
                MATCH -> todo.setDoneNow()
                ANTI_MATCH -> todo.antiTriggered()
                else -> false
            }
        }
    }

    @HandleEvent
    private fun onGuiRenderOverlay() {
        if (!config.enabled) return
        if (todos.isEmpty()) return
        val display = mutableListOf<Renderable>()
        for ([index, todo] in todos.withIndex()) {
            val renderable: Renderable
            try {
                renderable = todo.getRenderable() ?: continue
            } catch (_: Exception) {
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
