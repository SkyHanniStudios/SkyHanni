package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.config.NoConfigLink
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class DevToolConfig {
    // TODO rename to GraphEditor
    @Expose
    @ConfigOption(name = "Graph Tools", desc = "")
    @Accordion
    val graph: GraphEditorConfig = GraphEditorConfig()

    @Expose
    @NoConfigLink
    val chatProgressPosition: Position = Position(1, 160)

    @Expose
    @ConfigOption(name = "LOS Face Test", desc = "")
    @Accordion
    val canSeeFace: TestCanSeeFaceConfig = TestCanSeeFaceConfig()

    @Expose
    @ConfigOption(name = "Record Animations", desc = "")
    @Accordion
    val recordAnimations: RecordAnimationsConfig = RecordAnimationsConfig()
}
