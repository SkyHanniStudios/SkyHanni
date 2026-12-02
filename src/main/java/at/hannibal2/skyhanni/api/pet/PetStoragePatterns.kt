package at.hannibal2.skyhanni.api.pet

import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
internal object PetStoragePatterns {

    private val patternGroup = RepoPattern.group("misc.pet.storage")

    @RegexTest(
        "Pets",
        "(1/3) Pets",
        "Pets (1/3)",
        "(6/6) Pets",
        "Pets: \"a\"",
        "Pets: \"e\" (1/2)",
        "(6/6) Pets: \"e\"",
    )
    val mainPetMenuNamePattern by patternGroup.pattern(
        "menu.gui.name",
        "(?:\\(\\d+\\/\\d+\\) )?Pets(?:: \"(?<search>.*)\")?(?: \\(\\d+\\/\\d+\\))? ?",
    )

    @RegexTest("Pets")
    val mainPetMenuTitleItemNamePattern by patternGroup.pattern(
        "menu.gui.titleitem.name",
        "Pets",
    )

    @RegexTest(
        "[Lvl 8] Squid",
        "[Lvl 100] Hermit Crab",
        "[Lvl 200] [122✦] Golden Dragon",
        "[Lvl 67] T-Rex",
    )
    @Suppress("MaxLineLength")
    val petMenuPetStackNamePattern by patternGroup.pattern(
        "menu.petstack.name",
        "\\[Lvl (?<level>[\\d,]+)] (?:\\[\\d+(?<altskin>✦)] )?(?<pet>[\\w -]+?)(?<skin> ✦)?",
    )

    @RegexTest(
        " [Lvl 100] Hedgehog",
        " [Lvl 68] Blaze",
        " [Lvl 51] Kuudra",
        " [Lvl 100] Flying Fish",
        " [Lvl 100] Chicken ✦",
        " [Lvl 200] [122✦] Golden Dragon",
        " [Lvl 67] T-Rex",
        fails = [" No pet selected"],
    )
    @Suppress("MaxLineLength")
    val petTabWidgetNamePattern by patternGroup.pattern(
        "tab.name",
        " \\[Lvl (?<level>[\\d,]+)] (?:\\[\\d+(?<altskin>✦)\\] )?(?<pet>[\\w -]+?)(?:(?<skin> ✦))?$",
    )

    @RegexTest(
        " +163,119,730.2 XP",
        " 33,915/179.7k XP (18.9%)",
        " 2,877.5/9.7k XP (29.7%)",
        " 931,886.2/1.4M XP (67.2%)",
        " 251,016.4/561.7k XP (44.7%)",
        " 3,138.4/9.7k XP (32.4%)",
        " MAX LEVEL",
    )
    @Suppress("MaxLineLength")
    val petTabWidgetXpPattern by patternGroup.pattern(
        "tab.xp",
        " (?:(?<max>MAX LEVEL)|(?:\\+)?(?<current>[\\d,.kM]+)(?:(?:|\\/)*(?<next>[\\d,.kM]+))? XP(?: \\((?<percentage>[\\d.]+)%\\))?)",
    )

    @RegexTest(
        "Selected pet: Chicken ✦",
        "Selected pet: Rift Ferret",
        "Selected pet: Endermite",
        "Selected pet: T-Rex",
        fails = ["Selected pet: None"],
    )
    val petMenuSelectedPetNamePattern by patternGroup.pattern(
        "menu.selected.name.colorless",
        "Selected pet: (?!None$)(?<pet>[\\w -]+)(?<skin> ✦)?",
    )

    @RegexTest(
        "Progress to Level 52: 29.7%",
        "Progress to Level 2: 0%",
        "Progress to Level 69: 18.9%",
        "MAX LEVEL",
    )
    val petMenuSelectedPetProgressPattern by patternGroup.pattern(
        "menu.selected.progress.colorless",
        "(?:MAX LEVEL|Progress to Level (?<next>\\d+): (?<percentage>[\\d.]+)%)",
    )

    @RegexTest(
        "                          2,877.5/9.7k",
        "                          33,915/179.7k",
        "                          931,886.2/1.4M",
        "                          0/660",
        "▸ 25,353,248 XP",
    )
    val petMenuSelectedPetXpPattern by patternGroup.pattern(
        "menu.selected.xp.colorless",
        "(?:▸| )*(?<current>[\\d,.kM]+)(?: XP|(?:\\/)*(?<next>[\\d,.kM]+))",
    )

    @RegexTest(
        "§cAutopet §eequipped your §7[Lvl 100] §6Mosquito§e! §a§lVIEW RULE",
        "§cAutopet §eequipped your §7[Lvl 100] §5Rabbit§9 ✦§e! §a§lVIEW RULE",
        "§cAutopet §eequipped your §7[Lvl 200] §6[122✦] Golden Dragon§e! §a§lVIEW RULE",
        "§cAutopet §eequipped your §7[Lvl 200] §8[§6335§8§4✦§8] §6Golden Dragon§e! §a§lVIEW RULE",
    )
    @Suppress("MaxLineLength")
    val autoPetMessagePattern by patternGroup.pattern(
        "autopet.message.formatted",
        "§cAutopet §eequipped your §7\\[Lvl (?<level>\\d+)] §(?<rarity>.)(?:\\[(?:§.)*\\d+(?:§.)*(?<altskin>✦)(?:§.)*] (?:§.)*)?(?<pet>[^§!]+?)(?<skin>§. ✦)?§e! §a§lVIEW RULE(?: \\(\\d+\\))?",
    )

    @RegexTest(
        "Held Item: Poignant Lucky Clover",
        "Equip: [Lvl 200] Rose Dragon Held Item: Poignant Lucky Clover",
    )
    val autoPetHoverHeldItemPattern by patternGroup.pattern(
        "autopet.hover.helditem.colorless",
        ".*Held Item: (?<item>.*)",
    )

    @RegexTest(
        "Your pet is now holding Burnt Texts.",
        "Your pet is now holding Combat Exp Boost.",
        "Your pet is now holding Burnt Texts.",
    )
    val petItemHeldMessagePattern by patternGroup.pattern(
        "chat.helditem",
        "Your pet is now holding (?<item>.+?)\\.",
    )

    @RegexTest("You removed Quick Claw from your pet!")
    val petItemRemovedMessagePattern by patternGroup.pattern(
        "chat.removedhelditem",
        "You removed (?<item>.+?) from your pet!",
    )
}
