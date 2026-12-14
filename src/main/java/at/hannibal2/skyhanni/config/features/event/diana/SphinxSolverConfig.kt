package at.hannibal2.skyhanni.config.features.event.diana

import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class SphinxSolverConfig {

    @Expose
    @ConfigOption(
        name = "Recolor correct answers",
        desc = "Makes correct answers green."
    )
    @ConfigEditorBoolean
    var recolourCorrectAnswer: Boolean = false

    @Expose
    @ConfigOption(
        name = "Recolor wrong answers",
        desc = "Makes wrong answers red."
    )
    @ConfigEditorBoolean
    var recolourIncorrectAnswer: Boolean = false

    @Expose
    @ConfigOption(
        name = "Unclickable wrong answers",
        desc = "Makes incorrect Sphinx answers unclickable."
    )
    @ConfigEditorBoolean
    var removeClickabilityFromWrongAnswers: Boolean = false

    @Expose
    @ConfigOption(
        name = "Remove wrong answers",
        desc = "Removes wrong answers from chat entirely."
    )
    @ConfigEditorBoolean
    var fullyRemoveIncorrectAnswersFromChat: Boolean = false
    
}