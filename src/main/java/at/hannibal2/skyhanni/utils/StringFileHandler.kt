package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.config.ConfigManager
import com.google.gson.Gson
import com.google.gson.JsonElement
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException

class StringFileHandler(private val file: File) {
    private val backupFile = file.resolveSibling("${file.name}.bak")
    private val tempFile = file.resolveSibling("${file.name}.tmp")

    @Throws(IOException::class)
    fun load(): String = try {
        file.readText()
    } catch (e: Exception) {
        if (backupFile.exists()) backupFile.readText()
        else throw e
    }

    @Throws(IOException::class)
    fun save(content: String, attempt: Int = 0) {
        try {
            tempFile.writeText(content)
            if (file.exists()) file.copyTo(backupFile, overwrite = true)
            OSUtils.atomicMoveFile(tempFile, file)
            backupFile.delete()
        } catch (e: AccessDeniedException) {
            if (attempt >= 5) throw e
            Thread.sleep(50L)
            save(content, attempt + 1)
        } catch (e: Exception) {
            tempFile.delete()
            if (backupFile.exists()) backupFile.copyTo(file, overwrite = true)
            throw e
        }
    }

    fun delete() {
        if (file.exists()) file.delete()
        if (backupFile.exists()) backupFile.delete()
        if (tempFile.exists()) tempFile.delete()
    }

    fun getJson(gson: Gson = ConfigManager.gson): JsonElement? = runCatching {
        gson.fromJson(load(), JsonElement::class.java)
    }.getOrNull()

    fun writeJson(json: JsonElement, gson: Gson = ConfigManager.gson): Boolean = runCatching {
        save(gson.toJson(json))
    }.isSuccess
}
