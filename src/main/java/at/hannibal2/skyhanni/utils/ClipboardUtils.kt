package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod.async
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import com.mojang.blaze3d.platform.ClipboardManager
import kotlinx.coroutines.Deferred

//? if >= 26.3 {
import org.lwjgl.sdl.SDLError
//?} else {
/*import net.minecraft.client.Minecraft
*///?}
//? if 26.3 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import org.lwjgl.sdl.SDLClipboard
import org.lwjgl.system.MemoryUtil
import java.nio.charset.StandardCharsets*/
//? }

object ClipboardUtils {
    private val clipboardCoroutineSettings = CoroutineSettings(
        "clipboardAccess",
        withIOContext = true,
    )

    @Deprecated("Use copyToClipboardAsync instead", ReplaceWith("copyToClipboardAsync(text).await()"))
    fun copyToClipboard(text: String, step: Int = 0) = copyToClipboardInternal(text, step)

    fun copyToClipboardAsync(text: String, step: Int = 0): Deferred<Boolean?> = clipboardCoroutineSettings.async {
        copyToClipboardInternal(text, step)
    }

    private fun copyToClipboardInternal(text: String, step: Int = 0): Boolean = runCatching {
        ClipboardManager().setClipboard(
            //? if 26.2
            //Minecraft.getInstance().window,
            text,
        )
        true
    }.getOrElse {
        if (step == 3) {
            ErrorManager.logErrorWithData(it, "Error while trying to access the clipboard.")
            false
        } else copyToClipboardInternal(text, step + 1)
    }

    fun readFromClipboard(step: Int = 0): String? {
        var shouldRetry = false

        //? if >= 26.3 {
        SDLError.SDL_ClearError()
        val clipboard = ClipboardManager().getClipboard()
        shouldRetry = !SDLError.SDL_GetError().isNullOrEmpty()
        //?} else {
        /*val clipboard = ClipboardManager().getClipboard(Minecraft.getInstance().window) { _, _ ->
            shouldRetry = true
        }
        *///?}

        return if (!shouldRetry) clipboard
        else if (step == 3) {
            ErrorManager.logErrorStateWithData(
                "can not read clipboard",
                "clipboard can not be accessed after 3 retries",
            )
            null
        } else readFromClipboard(step + 1)
    }

    //? if 26.3 {
    /*fun fixLargeClipboardText(text: CharSequence, original: Operation<Boolean>): Boolean {
        try {
            return original.call(text)
        } catch (_: OutOfMemoryError) {
            val encoded = (text as String).toByteArray(StandardCharsets.UTF_8)

            val buffer = MemoryUtil.memAlloc(encoded.size + 1)
            try {
                buffer.put(encoded).put(0.toByte()).flip()
                return SDLClipboard.SDL_SetClipboardText(buffer)
            } finally {
                MemoryUtil.memFree(buffer)
            }
        }
    }*/
    //? }
}
