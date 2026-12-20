package at.hannibal2.skyhanni.utils

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Reads fields out of a base64 skull or skin texture property.
 */
object SkullTextureUtils {

    fun textureUrl(base64Texture: String): String? = read(base64Texture) {
        it.getAsJsonObject("textures")?.getAsJsonObject("SKIN")?.get("url")?.asString
    }

    fun profileId(base64Texture: String): String? = read(base64Texture) { it.get("profileId")?.asString }

    private fun read(base64Texture: String, field: (JsonObject) -> String?): String? = runCatching {
        field(JsonParser.parseString(StringUtils.decodeBase64(base64Texture)).asJsonObject)
    }.getOrNull()
}
