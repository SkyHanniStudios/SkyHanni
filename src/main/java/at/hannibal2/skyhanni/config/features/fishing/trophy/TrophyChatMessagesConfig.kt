package at.hannibal2.skyhanni.config.features.fishing.trophy

// TODO: make this a base class once the config tooling also reads inherited @Expose fields
@Suppress("StorageNeedsExpose")
interface TrophyChatMessagesConfig {
    var enabled: Boolean
    var design: DesignFormat
    var totalAmount: Boolean
    var tooltip: Boolean
    var duplicateHider: Boolean
    var bronzeHider: Boolean
    var silverHider: Boolean
    var goldAlert: Boolean
    var diamondAlert: Boolean
    var playSound: Boolean

    enum class DesignFormat(private val displayName: String) {
        STYLE_1("Style 1"),
        STYLE_2("Style 2"),
        STYLE_3("Style 3"),
        ;

        override fun toString() = displayName
    }
}
