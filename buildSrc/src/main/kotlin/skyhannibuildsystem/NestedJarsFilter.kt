package skyhannibuildsystem

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.io.FilterReader
import java.io.Reader

class NestedJarsFilter(reader: Reader) : FilterReader(reader) {

    var nestedJars: Set<File> = emptySet()

    private val filtered by lazy {
        val modJson = JsonParser.parseReader(`in`).asJsonObject
        val jars = modJson.getAsJsonArray("jars") ?: JsonArray().also { modJson.add("jars", it) }
        nestedJars.map { it.name }.sorted().forEach { name ->
            jars.add(JsonObject().apply { addProperty("file", "META-INF/jars/$name") })
        }
        GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(modJson).reader()
    }

    override fun read(): Int = filtered.read()

    override fun read(buffer: CharArray, offset: Int, length: Int): Int = filtered.read(buffer, offset, length)
}
