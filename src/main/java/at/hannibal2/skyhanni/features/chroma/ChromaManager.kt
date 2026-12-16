package at.hannibal2.skyhanni.features.chroma

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigEditorGradient
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.core.elements.GuiOptionEditorGradient
import at.hannibal2.skyhanni.config.features.chroma.ChromaConfig
import at.hannibal2.skyhanni.config.features.chroma.GradientSettings
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.system.LazyVar
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor
import me.owdding.chroma.gradient.GradientFill.animatedGradient
import me.owdding.chroma.gradient.TexturedGradient
import me.owdding.chroma.gradient.textShader
import me.owdding.chroma.gradient.util.GradientDirection
import me.owdding.chroma.gradient.util.GradientShader
import me.owdding.chroma.gradient.withTextShader
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style

@SkyHanniModule
object ChromaManager {

    val config get(): ChromaConfig = SkyHanniMod.feature.gui.chroma
    const val CHROMA_PREVIEW_COLOR_CODE = '\uE002'

    var currentGradientShader by LazyVar { createGradientShader() }
        private set
    val gradientShader get() = currentGradientShader

    fun drawGradient(x: Int, y: Int, width: Int, height: Int) {
        DrawContextUtils.drawContext.animatedGradient(x, y, width, height, gradientShader)
    }

    fun texturedGradientPipeline(): RenderPipeline = TexturedGradient.guiTexturedGradient(gradientShader)

    fun injectConfigProcessor(processor: MoulConfigProcessor<*>) {
        processor.registerConfigEditor(ConfigEditorGradient::class.java) { option, _ ->
            GuiOptionEditorGradient(option)
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(31, "chroma", "gui.chroma")
        event.transform(152, "gui.chroma") { element ->
            val obj = element.asJsonObject
            val chromaSize = obj.get("chromaSize")?.asFloat ?: 30f
            val chromaSpeed = obj.get("chromaSpeed")?.asFloat?.let { it / 6f } ?: 1f
            val chromaDirection: GradientDirection = obj.get("chromaDirection")?.asString.let {
                when (it) {
                    "FORWARD_RIGHT" -> UP_RIGHT
                    "FORWARD_LEFT" -> UP_LEFT
                    "BACKWARD_RIGHT" -> DOWN_RIGHT
                    "BACKWARD_LEFT" -> DOWN_LEFT
                    else -> UP_RIGHT
                }
            }
            val chromaColors = GradientSettings.DEFAULT.colors
            val newGradientSettings = GradientSettings(
                size = chromaSize,
                speed = chromaSpeed,
                direction = chromaDirection,
                colors = chromaColors
            )
            obj.add("gradientSettings", ConfigManager.gson.toJsonTree(newGradientSettings))
            obj
        }
    }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(
            config.gradientSettings,
        ) { currentGradientShader = createGradientShader() }
    }

    private fun createGradientShader(): GradientShader {
        with(config.gradientSettings.get()) {
            val colors = colors.ifEmpty {
                listOf(ChromaColour.fromStaticRGB(255, 255, 255, 255))
            }.map { it.getEffectiveColourRGB() }
            val gradient = GradientShader(colors, direction, speed)
            return gradient
        }
    }

    fun resetChromaSettings() {
        config.gradientSettings.set(GradientSettings.DEFAULT)
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestchroma") {
            description = "Test commands for Chroma"
            category = DEVELOPER_TEST
            literalCallback("reset") {
                resetChromaSettings()
                ChatUtils.chat("Reset Chroma settings to default.")
            }
            literalCallback("apply") {
                currentGradientShader = createGradientShader()
                ChatUtils.chat("Force applied Chroma settings.")
            }
            literalCallback("preview") {
                ChatUtils.chat(
                    componentBuilder {
                        append("This is: ")
                        appendWithChroma("Component Chroma")
                    }
                )
                ChatUtils.chat("This is: §${CHROMA_PREVIEW_COLOR_CODE}Legacy Color Code Chroma")
            }
        }
    }

    @JvmStatic
    fun setChromaColorStyle(style: Style, @Suppress("unused") text: String, colorCode: Char): Style {
        if (!SkyHanniMod.feature.gui.chroma.enabled.get()) return style
        if (colorCode.lowercaseChar() == 'z' || colorCode == CHROMA_PREVIEW_COLOR_CODE) {
            return style.withTextShader(ChromaShaderBridge)
        }
        return style
    }

    fun MutableComponent.withChroma(): MutableComponent {
        this.textShader = ChromaShaderBridge
        return this
    }

    fun MutableComponent.appendWithChroma(text: String, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(Component.literal(text).apply { withChroma() }.apply(init))
    }
}
