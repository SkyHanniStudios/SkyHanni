package at.hannibal2.skyhanni.features.event.diana

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.ChatFormatting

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
        " {3}[A-C]\\) (?<answer>[\\w+' ]+)",
    )

    private var currentSphinxQuestion: String? = null
    private val config get() = SkyHanniMod.feature.event.diana.sphinxSolver

    @HandleEvent//(onlyOnIsland = HUB)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        // if (!DianaApi.isRitualActive()) return
        val message = event.cleanMessage
        val type = getCurrentSphinxAnswerType(message)
        if (message.isBlank()) return
        if (type == INCORRECT) {
            if (config.fullyRemoveIncorrectAnswersFromChat) event.blockedReason = "incorrect_sphinx"
            return
        }
        if (type == CORRECT) return
        currentSphinxQuestion = DianaApi.sphinxAnswers.keys.firstOrNull { it == message }
    }

    @HandleEvent//(onlyOnIsland = HUB)
    private fun onChatMessage(event: SkyHanniChatEvent.Modify) {
        // if (!DianaApi.isRitualActive()) return
        val message = event.cleanMessage
        val type = getCurrentSphinxAnswerType(message)
        when (type) {
            INCORRECT -> {
                if (config.recolourIncorrectAnswer) {
                    val component = message.asComponent().withStyle(ChatFormatting.RED)
                    event.replaceComponent(component, "wrong Sphinx")
                }
            }

            CORRECT -> {
                if (config.recolourCorrectAnswer) {
                    val component = message.asComponent().withStyle(ChatFormatting.GREEN)
                    event.replaceComponent(component, "correct Sphinx")
                }
            }

            else -> return
        }
    }

    private fun getCurrentSphinxAnswerType(message: String): SphinxAnswer? {
        sphinxAnswerPattern.matchMatcher(message) {
            val answer = groupOrNull("answer") ?: return null
            val current = DianaApi.sphinxAnswers[currentSphinxQuestion] ?: return null
            return if (current.wrongAnswers.contains(answer)) INCORRECT
            else CORRECT
        }
        return null
    }

    private enum class SphinxAnswer {
        CORRECT,
        INCORRECT,
    }

    /*
    private fun sendFake(message: String) = addChatMessageToChat(componentBuilder { append(message) }, true)

    private fun createFakeMessages() {
        DianaApi.sphinxAnswers.forEach { [question, answers] ->
            sendFake(question)
            answers.wrongAnswers.forEach {
                sendFake("   A) $it")
            }
            answers.correctAnswers.forEach {
                sendFake("   B) $it")
            }
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shfakesphinxmessages") {
            description = "sends fake sphinx messages."
            category = CommandCategory.DEVELOPER_TEST
            simpleCallback { createFakeMessages() }
        }
    }
    */

}
