package at.hannibal2.skyhanni.features.chroma

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigEditorChromaColourList
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.core.elements.GuiOptionEditorChromaColourList
import at.hannibal2.skyhanni.config.features.chroma.ChromaConfig
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.system.LazyVar
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor
import me.owdding.chroma.GradientDirection
import me.owdding.chroma.GradientFill.animatedGradient
import me.owdding.chroma.GradientShader
import me.owdding.chroma.TextShader
import me.owdding.chroma.TexturedGradient
import me.owdding.chroma.textShader
import me.owdding.chroma.withTextShader
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style

@SkyHanniModule
object ChromaManager {

    val config get(): ChromaConfig = SkyHanniMod.feature.gui.chroma
    const val CHROMA_PREVIEW_COLOR_CODE = '\uE002'

    private data class ChromaShaders(val gradient: GradientShader, val text: TextShader)

    private var shaders by LazyVar { createChromaShaders() }

    val gradientShader get() = shaders.gradient
    val chromaShader get() = shaders.text

    fun drawGradient(x: Int, y: Int, width: Int, height: Int) {
        DrawContextUtils.drawContext.animatedGradient(x, y, width, height, gradientShader)
    }

    fun texturedGradientPipeline(): RenderPipeline = TexturedGradient.guiTexturedGradient(gradientShader)

    fun injectConfigProcessor(processor: MoulConfigProcessor<*>) {
        processor.registerConfigEditor(ConfigEditorChromaColourList::class.java) { option, _ ->
            GuiOptionEditorChromaColourList(option)
        }
    }

    @JvmStatic
    fun resetChromaSettings() {
        with(config) {
            chromaSize.set(30f)
            chromaSpeed.set(6f)
            chromaDirection.set(ChromaConfig.Direction.FORWARD_RIGHT)
            colors.set(ChromaConfig.defaultColors())
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(31, "chroma", "gui.chroma")
    }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(
            config.chromaDirection,
            config.chromaSize,
            config.chromaSpeed,
            config.colors,
        ) { shaders = createChromaShaders() }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestchroma") {
            description = "Test commands for Chroma"
            category = DEVELOPER_TEST
            literalCallback("reset") {
                resetChromaSettings()
            }
            literalCallback("apply") {
                shaders = createChromaShaders()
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

    private fun createChromaShaders(): ChromaShaders {
        val speed = config.chromaSpeed.get() / 6f
        val direction: GradientDirection = when (config.chromaDirection.get()) {
            FORWARD_RIGHT -> DOWN_RIGHT
            FORWARD_LEFT -> UP_LEFT
            BACKWARD_RIGHT -> DOWN_LEFT
            BACKWARD_LEFT -> UP_RIGHT
            else -> DOWN_RIGHT
        }
        val colors = config.colors.get().ifEmpty {
            listOf(ChromaColour.fromStaticRGB(255, 255, 255, 255))
        }.map { it.getEffectiveColourRGB() }
        val gradient = GradientShader(colors, direction, speed)
        return ChromaShaders(gradient, gradient.asTextShader())
    }

    @JvmStatic
    fun setChromaColorStyle(style: Style, @Suppress("unused") text: String, colorCode: Char): Style {
        if (!SkyHanniMod.feature.gui.chroma.enabled.get()) return style
        if (colorCode.lowercaseChar() == 'z' || colorCode == CHROMA_PREVIEW_COLOR_CODE) {
            return style.withTextShader(chromaShader)
        }
        return style
    }

    fun MutableComponent.withChroma(): MutableComponent {
        this.textShader = chromaShader
        return this
    }

    fun MutableComponent.appendWithChroma(text: String, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(text).apply { withChroma() }.apply(init)
    }
}
