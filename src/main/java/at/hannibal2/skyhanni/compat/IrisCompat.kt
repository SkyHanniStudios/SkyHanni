package at.hannibal2.skyhanni.compat

//? if iris_compat {
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.mojang.renderpearl.api.pipeline.RenderPipeline
//?}

//? if iris_compat
@SkyHanniModule
object IrisCompat {

    enum class IrisProgram {
        BASIC,
        LINES,
        TEXTURED,
    }

    //? if iris_compat {
    private const val IRIS_BASE_PATH = "net.irisshaders.iris.api.v0"
    private const val IRIS_PROGRAM_PATH = "$IRIS_BASE_PATH.IrisProgram"
    private const val IRIS_API_PATH = "$IRIS_BASE_PATH.IrisApi"

    private val isIrisLoaded by lazy { PlatformUtils.isModInstalled("iris") }
    private val irisProgramEnum by lazy { Class.forName(IRIS_PROGRAM_PATH) }

    private fun IrisProgram.asJavaEnum(): Any = java.lang.Enum.valueOf(
        irisProgramEnum.asSubclass(Enum::class.java),
        this.name
    )

    @HandleEvent
    private fun onInitFinished() {
        if (!isIrisLoaded) return
        try {
            val irisApiClass = Class.forName(IRIS_API_PATH)
            val irisInstance = irisApiClass.getMethod("getInstance").invoke(null)
            val irisInstanceClass = irisInstance?.javaClass ?: return
            val pipelineMethod = runCatching {
                irisInstanceClass.getMethod(
                    "assignPipeline",
                    RenderPipeline::class.java,
                    irisProgramEnum
                )
            }.getOrNull() ?: return

            SkyHanniRenderPipeline.entries.forEach { shPipeline ->
                try {
                    pipelineMethod.invoke(irisInstance, shPipeline(), shPipeline.irisProgram.asJavaEnum())
                    println("WEEEWOOOOOOOOOOOOO\n\n\n\n\n\n\n\n\nIt worked")
                } catch (exception: Exception) {
                    ErrorManager.logErrorWithData(exception, "Failed to assign Iris pipeline!")
                }
            }
        } catch (exception: Exception) {
            ErrorManager.logErrorWithData(exception, "Failed to initialize Iris compat!")
        }
    }
    //?}
}
