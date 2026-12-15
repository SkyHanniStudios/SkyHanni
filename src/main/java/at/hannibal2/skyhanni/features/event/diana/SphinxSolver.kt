package at.hannibal2.skyhanni.features.event.diana

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component

@SkyHanniModule
object SphinxSolver {

    private val patternGroup = RepoPattern.group("event-diana.sphinx")

    /**
     * WRAPPED-REGEX-TEST: "   A) Slime"
     * WRAPPED-REGEX-TEST: "   B) Spider"
     * WRAPPED-REGEX-TEST: "   C) Mushroom Desert"
     */
    private val sphinxAnswerPattern by patternGroup.pattern(
        "answer",
        " {3}[A-C]\\) (?<answer>[\\w+ ]+)",
    )

    private var currentSphinxQuestion: String? = null
    private val config get() = SkyHanniMod.feature.event.diana.sphinxSolver

    @HandleEvent(onlyOnIsland = HUB)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!DianaApi.isRitualActive()) return
        val message = event.cleanMessage
        val type = getCurrentSphinxAnswerType(message)
        if (message.isBlank()) return
        if (type == INCORRECT) {
            if (config.fullyRemoveIncorrectAnswersFromChat) event.blockedReason = "incorrect_sphinx"
            return
        }
        if (type == CORRECT) return
        currentSphinxQuestion = DianaApi.sphinxQuestions.keys.firstOrNull { it == message }
    }

    @HandleEvent(onlyOnIsland = HUB)
    private fun onChatMessage(event: SkyHanniChatEvent.Modify) {
        if (!DianaApi.isRitualActive()) return
        val message = event.cleanMessage
        val type = getCurrentSphinxAnswerType(message)
        when (type) {
            INCORRECT -> {
                if (config.removeClickabilityFromWrongAnswers) {
                    val original = event.chatComponent
                    val newComponent = Component.empty().apply {
                        append(original.copy().withStyle { it.withClickEvent(null) })
                        original.siblings.forEach { component ->
                            append(
                                component.copy().withStyle { it.withClickEvent(null) },
                            )
                        }
                    }
                    event.replaceComponent(newComponent, "remove clickability from incorrect Sphinx Answer")
                }
                if (config.recolourIncorrectAnswer) {
                    val component = event.chatComponent.copy()
                    val newComponent = component.withStyle(ChatFormatting.RED)
                    event.replaceComponent(newComponent, "recolor incorrect Sphinx answer")
                }
            }

            CORRECT -> {
                if (config.recolourCorrectAnswer) {
                    val component = event.chatComponent.copy()
                    val newComponent = component.withStyle(ChatFormatting.GREEN)
                    event.replaceComponent(newComponent, "recolor correct Sphinx answer")
                }
            }

            else -> return
        }
    }

    private fun getCurrentSphinxAnswerType(message: String): SphinxAnswer? {
        sphinxAnswerPattern.matchMatcher(message) {
            val answer = groupOrNull("answer") ?: return null
            val current = DianaApi.sphinxQuestions[currentSphinxQuestion] ?: return null
            return if (current.wrongAnswers.contains(answer)) INCORRECT
            else CORRECT
        }
        return null
    }

    private enum class SphinxAnswer {
        CORRECT,
        INCORRECT,
    }

}
