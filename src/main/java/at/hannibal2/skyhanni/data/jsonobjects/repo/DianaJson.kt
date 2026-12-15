package at.hannibal2.skyhanni.data.jsonobjects.repo

import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName

data class DianaJson(
    @Expose @SerializedName("spade_types") val spadeTypes: List<NeuInternalName>,
    @Expose @SerializedName("sphinx_questions_new") val sphinxQuestions: Map<String, SphinxQuestions>,
    @Expose @SerializedName("mythological_mobs") val mythologicalCreatures: Map<String, MythologicalCreatureType>,
)

data class SphinxQuestions(
    @Expose @SerializedName("wrong") val wrongAnswers: List<String>,
    @Expose @SerializedName("correct") val correctAnswers: List<String>,
)

@KSerializable
data class MythologicalCreatureType(
    @Expose val name: String,
    @Expose val rare: Boolean = false,
    @Expose @SerializedName("short_names") val shortNames: List<String>? = null,
) {
    // If the class is annotated by @KSerializable, Gson directly uses the main data class constructor, meaning that
    // lazy fields get property initialized.
    val cleanName by lazy { name.removeColor() }
    val trackerId by lazy { cleanName.replace(" ", "_").uppercase() }
    val mobAliases by lazy { listOf(cleanName.lowercase()) + (shortNames.orEmpty()) }
}
