package at.hannibal2.skyhanni.utils.json

import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

open class SimpleTypedTypeAdapter<P, T>(
    private val jsonRead: JsonReader.() -> P,
    private val jsonWrite: JsonWriter.(P) -> Unit,
    val serializer: T.() -> P,
    val deserializer: P.() -> T,
) : TypeAdapter<T>() {

    override fun write(writer: JsonWriter, value: T?) {
        if (value == null) writer.nullValue()
        else writer.jsonWrite(serializer(value))
    }

    override fun read(reader: JsonReader): T? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        return deserializer(reader.jsonRead())
    }
}

class SimpleStringTypeAdapter<T>(
    serializer: T.() -> String,
    deserializer: String.() -> T,
) : SimpleTypedTypeAdapter<String, T>(JsonReader::nextString, JsonWriter::value, serializer, deserializer) {

    companion object {
        val enumReplacementMap = mutableMapOf<Enum<*>, String>()

        @Suppress("UNCHECKED_CAST")
        internal fun forEnum(clazz: Class<out Enum<*>>, default: Enum<*>? = null): TypeAdapter<*> {
            val constants = clazz.enumConstants as Array<Enum<*>>
            return SimpleStringTypeAdapter<Any>(
                serializer = { (this as Enum<*>).let { if (it == default) enumReplacementMap[it] ?: it.name else it.name } },
                deserializer = {
                    val normalized = replace(" ", "_").uppercase()
                    constants.firstOrNull { it.name == normalized }
                        ?: default?.also { enumReplacementMap[it] = this }
                        ?: error("Unknown ${clazz.simpleName} value: '$this'")
                },
            )
        }
    }
}

class SimpleLongTypeAdapter<T>(
    serializer: T.() -> Long,
    deserializer: Long.() -> T,
) : SimpleTypedTypeAdapter<Long, T>(JsonReader::nextLong, JsonWriter::value, serializer, deserializer)
