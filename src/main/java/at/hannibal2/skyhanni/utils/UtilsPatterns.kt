package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EnumUtils.enumJoinToPattern
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object UtilsPatterns {

    private val patternGroup = RepoPattern.group("utils")

    // COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY SPECIAL|ULTIMATE
    private val rarities = enumJoinToPattern<LorenzRarity> { it.rawName }

    @RegexTest(
        "a MYTHIC ACCESSORY a",
        "a SHINY MYTHIC DUNGEON CHESTPLATE a",
        "a VERY SPECIAL HATCESSORY a",
        "SHINY LEGENDARY DUNGEON BOOTS",
        "LEGENDARY DUNGEON BOOTS",
        "EPIC BOOTS",
        "COMMON",
        "COMMON COMBAT SHARD (ID C9)",
        "EPIC WATER SHARD (ID E5)",
        "Rarity: LEGENDARY",
        "Rarity: RARE",
        "a DIVINE a",
        "LEGENDARY DUNGEON ITEM",
        "a MYTHIC DUNGEON ITEM a",
        "LEGENDARY SLAYER SWORD",
    )
    @Suppress("MaxLineLength")
    val rarityLoreLinePattern by patternGroup.pattern(
        "item.lore.rarity.line.colorless",
        "^(?:Rarity: )?(?:a )?(?:SHINY )?(?<rarity>$rarities)(?: (?:DUNGEON|SLAYER))? ?(?<itemCategory>[A-Z].*?|)(?: a)?(?: \\(ID \\w\\d+\\))?$",
    )

    @RegexTest(
        "RARE CROP",
        "RARE CROPS",
    )
    val notRarityLoreLinePattern by patternGroup.pattern(
        "item.lore.not-rarity.line",
        "^RARE CROPS?$",
    )

    @RegexTest("§5Abiphone XIII Pro Giga")
    val abiPhonePattern by patternGroup.pattern(
        "item.name.abiphone",
        ".{2}Abiphone .*",
    )

    @RegexTest(
        "§fEnchanted Book",
        "§f§f§fEnchanted Book",
    )
    val enchantedBookPattern by patternGroup.pattern(
        "item.name.enchanted.book",
        "(?:§.)+Enchanted Book",
    )

    @RegexTest(
        "Obfuscated",
        "Hot Bait",
    )
    val baitPattern by patternGroup.pattern(
        "item.name.bait",
        "^Obfuscated.*|.* Bait$",
    )

    val enchantmentNamePattern by patternGroup.pattern(
        "item.neuitems.enchantmentname",
        "^(?<format>(?:§.)*)(?<name>[^§]+) (?<level>[IVXL]+)(?: Book)?$",
    )

    @RegexTest(
        "duplex i",
        "ultimate wise v",
        "chimera 2",
    )
    val cleanEnchantedNamePattern by patternGroup.pattern(
        "item.enchantment.clean.name",
        "(?i)(?<name>.*) (?<level>[IVXL]+|[0-9]+)",
    )

    val potionPattern by patternGroup.pattern(
        "item.name.potion",
        ".*Potion",
    )

    @RegexTest(
        "8x Enchanted Pork",
        "  §810x §r§bGlacite Jewel",
    )
    val readAmountBeforePattern by patternGroup.pattern(
        "item.amount.front",
        "(?:(?: +§8)?(?:\\+§.)?(?<amount>[\\d.,]+[km]?)x? )?(?<name>.*)",
    )
    val readAmountAfterPattern by patternGroup.pattern(
        "item.amount.behind",
        "(?<name>(?:§.)*(?:[^§] ?)+)(?:§8x(?<amount>[\\d,]+))?",
    )

    @Suppress("MaxLineLength")
    val timeAmountPattern by patternGroup.pattern(
        "time.amount",
        "(?:(?<y>\\d+) ?y(?:\\w* ?)?)?(?:(?<d>\\d+) ?d(?:\\w* ?)?)?(?:(?<h>\\d+) ?h(?:\\w* ?)?)?(?:(?<m>\\d+) ?m(?:\\w* ?)?)?(?:(?<s>\\d+) ?s(?:\\w* ?)?)?",
    )

    val playerChatPattern by patternGroup.pattern(
        "string.playerchat",
        "(?<important>.*?)(?:§[f7r])*: .*",
    )

    @RegexTest("8[§r§2164§r§8] §r§7❤ §r§a[VIP§6+§a] Heaven_Reaper§f§r§f: stop")
    val chatUsernamePattern by patternGroup.pattern(
        "string.chatusername",
        "^(?:§\\w\\[§\\w\\d+§\\w] )?(?:(?:§\\w)+\\S )?(?<rankedName>(?:§\\w\\[\\w.+] )?(?:§\\w)?(?<username>\\w+))(?: (?:§\\w)?\\[.+?])?",
    )
    val isRomanPattern by RepoPattern.pattern(
        "string.isroman",
        "^M{0,3}(?:CM|CD|D?C{0,3})(?:XC|XL|L?X{0,3})(?:IX|IV|V?I{0,3})",
    )

    @RegexTest("§5Large Enchanted Husbandry Sack")
    val sackPattern by patternGroup.pattern(
        "item.sack",
        ".*Sack",
    )

    @RegexTest("§5§kX§5 Rift-Transferable §kX")
    val riftTransferablePattern by patternGroup.pattern(
        "item.rift.transferable",
        "§5§kX§5 Rift-Transferable §kX",
    )
    @RegexTest(
        "§5§kX§5 Rift-Exportable §kX",
        "§5§kX§5 Rift-Exported §kX",
    )
    val riftExportablePattern by patternGroup.pattern(
        "item.rift.exportable",
        "§5§kX§5 Rift-Export(?:able|ed) §kX",
    )

    @RegexTest(
        "Late Winter",
        "Early Spring",
        "Summer",
    )
    val seasonPattern by patternGroup.pattern(
        "skyblocktime.season",
        "(?:Early |Late )?(?<season>Spring|Summer|Autumn|Winter)",
    )

    @RegexTest(
        "§l§r§e§lProfile: §r§aApple §r§7♲",
        "§l§r§e§lProfile: §r§aNot Allowed To Quit Skyblock Ever Again",
    )
    val tabListProfilePattern by patternGroup.pattern(
        "tablist.profile",
        "(?:§.)+Profile: §r§a(?<profile>[\\w\\s]+[^ §]).*",
    )

    @RegexTest(
        "oxsss",
        "Gillsplash",
    )
    val playerNamePattern by patternGroup.pattern(
        "string.playername",
        "[a-zA-Z0-9_]{2,16}",
    )

    val shopOptionsPattern by patternGroup.pattern(
        "inventory.shopoptions",
        "Shop Trading Options",
    )

    val skyblockMenuGuiPattern by patternGroup.pattern(
        "inventory.skyblockmenu",
        "SkyBlock Menu",
    )

    val skyblockMenuInventory = InventoryDetector { skyblockMenuGuiPattern }

    @RegexTest(
        "§7Source: §fVerdant Shard §8(C11)",
        "§7Source: §9Drowned Shard §8(R18)",
        "§7Source: §5Barbarian Duke X Shard §8(E27)",
        "§7Source: §6Galaxy Fish Shard §8(L41)",
        "§7Source: §6Starborn Shard §8(L44)",
        "§7Source: §fSea Archer Shard §8(C14)",
    )
    val attributeSourcePattern by patternGroup.pattern(
        "attribute.shard.source",
        "§7Source: §.(?<source>.+) Shard §8\\(\\w\\d+\\)"
    )
}
