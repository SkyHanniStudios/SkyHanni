package at.hannibal2.skyhanni.config.features.dev

enum class ChatDebugCategory(private val customDisplayName: String? = null) {
    PARTY_COMMANDS,
    SLAYER_REMAINING_KILLS,
    SLAYER,
    VAMPIRE_SLAYER,
    COMBAT,
    DAMAGE_INDICATOR,
    DRAGON_PROFIT,
    BINGO,
    DARK_AUCTION,
    DUNGEONS,
    DIANA,
    HARVEST_FEAST,
    FISHING,
    FORAGING,
    GARDEN,
    INVENTORY,
    MINING,
    CAKE_COUNTER,
    LAST_SERVERS,
    QUICK_MOD_MENU_SWITCH,
    DISCORD_RPC,
    VANQUISHER,
    REPUTATION,
    RIFT,
    ITEMS,
    NEU_ITEMS("NEU Items"),
    RENDERING,
    NAVIGATION,
    TRACKERS,
    GRAPH_EDITOR,
    BAZAAR,
    EFFECTS,
    HOTM("HOTM"),
    MOB_DETECTION,
    WAYPOINTS,
    COLLECTIONS,
    ELITE_API,
    EXPERIMENTATION,
    SACKS,
    PROFILE,
    ELECTION,
    LOCATION,
    TAB_WIDGETS,
    RESETTABLE,
    COMMANDS,
    ORE_MINE_EVENT,

    ;

    val displayName: String
        get() = customDisplayName ?: name.lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

    override fun toString(): String = displayName
}
