package at.hannibal2.skyhanni.data.jsonobjects.local

import com.google.gson.annotations.Expose

class KnownFeaturesJson {
    @Expose
    val knownFeatures: Map<String, List<String>> = emptyMap()
}
