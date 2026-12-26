package at.hannibal2.skyhanni.features.chroma

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigEditorChromaColourList
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.core.elements.GuiOptionEditorChromaColourList
import at.hannibal2.skyhanni.config.features.chroma.ChromaConfig
import at.hannibal2.skyhanni.config.features.chroma.ChromaColorSettings
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.system.LazyVar
import com.google.gson.JsonObject
import com.mojang.renderpearl.api.pipeline.RenderPipeline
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

    fun isEnabled(): Boolean = config.enabled.get()

    internal var gradientShader by LazyVar { createGradientShader() }
        private set

    fun drawGradient(x: Int, y: Int, width: Int, height: Int) {
        DrawContextUtils.drawContext.animatedGradient(x, y, width, height, gradientShader)
    }

    fun texturedGradientPipeline(): RenderPipeline = TexturedGradient.guiTexturedGradient(gradientShader)

    fun injectConfigProcessor(processor: MoulConfigProcessor<*>) {
        processor.registerConfigEditor(ConfigEditorChromaColourList::class.java) { option, _ ->
            GuiOptionEditorChromaColourList(option)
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
            val settings = JsonObject()
            settings.addProperty("width", chromaSize)
            settings.addProperty("speed", chromaSpeed)
            settings.addProperty("direction", chromaDirection.name)
            settings.add("colors", ConfigManager.gson.toJsonTree(ChromaColorSettings.DEFAULT_COLORS))
            obj.add("colorSettings", settings)
            obj
        }
    }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(
            config.colorSettings.width,
            config.colorSettings.speed,
            config.colorSettings.direction,
            config.colorSettings.colors,
        ) {
            refreshGradientShader()
        }
    }

    fun refreshGradientShader() {
        gradientShader = createGradientShader()
    }

    private fun createGradientShader(): GradientShader {
        val settings = config.colorSettings
        val colors = settings.colors.get().ifEmpty {
            ChromaColorSettings.DEFAULT_COLORS
        }.map { it.getEffectiveColourRGB() }
        return GradientShader(colors, settings.direction.get(), settings.speed.get())
    }

    fun resetChromaSettings() {
        val settings = ChromaColorSettings()
        config.colorSettings.width.set(settings.width.get())
        config.colorSettings.speed.set(settings.speed.get())
        config.colorSettings.direction.set(settings.direction.get())
        config.colorSettings.colors.set(settings.colors.get())
        // TODO: figure out why the onToggle listener doesn't trigger
        refreshGradientShader()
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
                refreshGradientShader()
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
        if (!isEnabled()) return style
        if (colorCode.lowercaseChar() == 'z' || colorCode == CHROMA_PREVIEW_COLOR_CODE) {
            return style.withTextShader(ChromaShaderBridge)
        }
        return style
    }

    fun Style.hasChroma(): Boolean {
        return this.textShader() == ChromaShaderBridge
    }

    fun Style.withChroma(): Style {
        return this.withTextShader(ChromaShaderBridge)
    }

    fun MutableComponent.withChroma(): MutableComponent {
        this.textShader = ChromaShaderBridge
        return this
    }

    fun MutableComponent.appendWithChroma(text: String, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(Component.literal(text).apply { withChroma() }.apply(init))
    }
}
