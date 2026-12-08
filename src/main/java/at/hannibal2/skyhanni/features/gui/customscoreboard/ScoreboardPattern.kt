package at.hannibal2.skyhanni.features.gui.customscoreboard

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import java.util.regex.Pattern

@SkyHanniModule
object ScoreboardPattern {
    private val patternGroup = RepoPattern.group("features.gui.customscoreboard")

    // Lines from the scoreboard
    private val scoreboardGroup by patternGroup.exclusiveGroup("scoreboard")

    @HandleEvent(RepositoryReloadEvent::class)
    fun onRepoReload() {
        UnknownLinesHandler.invalidateRemoteOnlyPatterns()
    }

    internal fun computeRemoteOnlyPatterns(): Array<Pattern> =
        scoreboardGroup.getUnusedPatterns().toTypedArray()

    // Main scoreboard
    private val mainSB = scoreboardGroup.group("main")

    @RegexTest("Motes: §5137,242")
    val motesPattern by mainSB.pattern(
        "motes",
        "(?:§.)*Motes: (?:§.)*(?<motes>[\\d,]+).*",
    )

    // TODO once we decide supporting 9.7.0 in patterns is non worthwhile remove copper option
    @RegexTest("Brass: §c3,416")
    val copperPattern by mainSB.pattern(
        "copper",
        "(?:§.)*Copper: (?:§.)*(?<copper>[\\d,]+).*",
    )

    @RegexTest(
        "Sowdust: §230,210,307",
        " Sowdust: §r§230,120,093",
    )
    val sowdustPattern by mainSB.pattern(
        "sowdust",
        "\\s?(?:§.)*Sowdust: (?:§.)*(?<sowdust>[\\d,]+)",
    )

    @RegexTest(
        "Sowdust: §26.5k §7(+912)",
        "Sowdust: §230.1M §7(+798)",
        "Sowdust: §22.7B §7(+12)",
        "Sowdust: §210.7k §7(+3.3k)",
        "Sowdust: §210.7k §7(+1.2M)",
    )
    val sowdustGainedPattern by mainSB.pattern(
        "sowdust-gained",
        "^(?:§.)*Sowdust: (?:§.)*[\\d,.kKmMbB]+ §7\\(\\+[\\d.kKmMbB]+\\)",
    )

    @RegexTest("Gems: §a350")
    val gemsPattern by mainSB.pattern(
        "gems",
        "(?:§.)*Gems: (?:§.)*(?<gems>[\\d,]+).*",
    )

    @RegexTest(" §5ф §dWizard Tower")
    val locationPattern by mainSB.pattern(
        "location",
        "\\s*(?<location>§.. .*)",
    )

    @RegexTest("§711/15/24 §8m10DH")
    val lobbyCodePattern by mainSB.pattern(
        "lobbycode",
        "\\s*§.(?:\\d{2}/?){3} §8(?<code>.*)",
    )

    @RegexTest(" Early Spring 13th")
    val datePattern by mainSB.pattern(
        "date",
        "\\s*(?:(?:Late|Early) )?(?:Spring|Summer|Autumn|Winter) \\d+(?:st|nd|rd|th)?.*",
    )

    @RegexTest(
        " §78:50am",
        " §75:50am §b☽",
    )
    val timePattern by mainSB.pattern(
        "time",
        "\\s*§7\\d+:\\d+(?:am|pm)\\s*(?<symbol>§b☽|§e☀|§.⚡|§.☔)?.*",
    )

    @RegexTest(
        "§ewww.hypixel.net",
        "§ealpha.hypixel.net",
    )
    val footerPattern by mainSB.pattern(
        "footer",
        "§e(?:www|alpha)\\.hypixel\\.net",
    )

    @RegexTest("§6Year 384 Votes")
    val yearVotesPattern by mainSB.pattern(
        "yearvotes",
        "§6Year \\d+ Votes",
    )

    @RegexTest(
        "§f||||||||||||||| §aFoxy",
        "§d|§f|||||||||||||| §dDiaz",
    )
    val votesPattern by mainSB.pattern(
        "votes",
        "§.\\|+(?:§f)?\\|+ §.+",
    )

    @RegexTest(
        "§7Waiting for",
        "§7your vote...",
    )
    val waitingForVotePattern by mainSB.pattern(
        "waitingforvote",
        "§7Waiting for|§7your vote\\.\\.\\.",
    )

    @RegexTest("North Stars: §d1,539")
    val northStarsPattern by mainSB.pattern(
        "northstars",
        "North Stars: §d(?<northstars>[\\w,]+).*",
    )

    @RegexTest(
        " §7♲ §7Ironman",
        " §a☀ §aStranded",
        " §9Ⓑ §9Bingo",
    )
    val profileTypePattern by mainSB.pattern(
        "profiletype",
        "\\s*(?:§7♲ §7Ironman|§a☀ §aStranded|§.Ⓑ §.Bingo).*",
    )

    // multi use
    private val multiUseSB = scoreboardGroup.group("multiuse")

    @RegexTest("Auto-closing in: §c1:58")
    val autoClosingPattern by multiUseSB.pattern(
        "autoclosing",
        "(?:§.)*Auto-closing in: §c(?:\\d+:)?\\d+",
    )

    @RegexTest("Starting in: §a0:02")
    val startingInPattern by multiUseSB.pattern(
        "startingin",
        "(?:§.)*Starting in: §.(?:\\d+:)?\\d+",
    )

    @RegexTest("Time Elapsed: §a48s")
    val timeElapsedPattern by multiUseSB.pattern(
        "timeelapsed",
        "(?:§.)*Time Elapsed: (?:§.)*(?<time>(?:\\w+[ydhms] ?)+)",
    )

    @RegexTest("Instance Shutdown In: §a01m 59s")
    val instanceShutdownPattern by multiUseSB.pattern(
        "instanceshutdown",
        "(?:§.)*Instance Shutdown In: (?:§.)*(?<time>(?:\\w+[ydhms] ?)+)",
    )

    @RegexTest("Time Left: §b11")
    val timeLeftPattern by multiUseSB.pattern(
        "timeleft",
        "(?:§.)*Time Left: (?:§.)*[\\w:,.\\s]+",
    )

    // dungeon scoreboard
    private val dungeonSB = scoreboardGroup.group("dungeon")

    @RegexTest(
        "§8- §c§4Power Dragon§a 497.3M§c",
        "§8- §c§4Power Dragon§a 497.3M",
    )
    val m7dragonsPattern by dungeonSB.pattern(
        "m7dragons",
        "§cNo Alive Dragons|§8- (?:§.)+[\\w\\s]+Dragon§a [\\w,.]+(?:§.${SkyblockStat.HEALTH.hypixelIcon})?",
    )
    val keysPattern by dungeonSB.pattern(
        "keys",
        "Keys: §.■ §.[✗✓] §.■ §a.x",
    )
    val clearedPattern by dungeonSB.pattern(
        "cleared",
        "(?:§.)*Cleared: (?:§.)*(?<percent>[\\w,.]+)% (?:§.)*\\((?:§.)*(?<score>[\\w,.]+)(?:§.)*\\)",
    )
    val soloPattern by dungeonSB.pattern(
        "solo",
        "§3§lSolo",
    )

    @RegexTest(
        "§a[H] §6Eisengolem §7[Lv48]",
        "§e[M] §b04032006 §a7,361§c❤",
        "§e[H] §bPhilipul §c§l769§c❤",
        "§e[A] §bProfessional §a19,504",
        "§e[B] §aAmoHaviju §a13,746§c❤",
        "§e[T] §bShadow_Sphin §a22,595",
    )
    @Suppress("MaxLineLength")
    val teammatesPattern by dungeonSB.pattern(
        "teammates",
        "(?:§.)*(?<classAbbv>\\[\\w]) (?:§.)*(?<username>\\w{2,16}) (?:(?:§.)*(?<classLevel>\\[Lvl?(?<level>[\\w,.]+)?]?)|§(?<color>.)(?:§.)*(?<health>[\\w,.]+)(?:§.)*.?)",
    )

    @RegexTest("§8 - §cChaos§a 1")
    val floor3GuardiansPattern by dungeonSB.pattern(
        "floor3guardians",
        "§. - §.(?:Healthy|Reinforced|Laser|Chaos)§a [\\w,.]*(?:§c${SkyblockStat.HEALTH.hypixelIcon})?",
    )

    // kuudra
    private val kuudraSB = scoreboardGroup.group("kuudra")

    @RegexTest("§f§lWave: §c§l2 §8- §a0:09")
    val wavePattern by kuudraSB.pattern(
        "wave",
        "(?:§.)*Wave: (?:§.)*\\d+(?:§.)*(?: §.- §.\\d+:\\d+)?",
    )

    @RegexTest("§fTokens: §565")
    val tokensPattern by kuudraSB.pattern(
        "tokens",
        "(?:§.)*Tokens: §.(?<tokens>[\\w,]+)",
    )

    @RegexTest(
        "Submerges In: §e01m 00s",
        "Submerges In: §e???",
    )
    val submergesPattern by kuudraSB.pattern(
        "submerges",
        "(?:§.)*Submerges In: (?:§.)*[\\w\\s?]+",
    )

    // farming
    private val farmingSB = scoreboardGroup.group("farming")

    @RegexTest(
        "§6§lGOLD §fmedals: §6111",
        "§f§lSILVER §fmedals: §f1,154",
        "§c§lBRONZE §fmedals: §c268",
    )
    val medalsPattern by farmingSB.pattern(
        "medals",
        "§[6fc]§l(?:GOLD|SILVER|BRONZE) §fmedals: §[6fc][\\d.,]+",
    )

    @RegexTest("   §cLocked")
    val lockedPattern by farmingSB.pattern(
        "locked",
        "\\s*§cLocked.*",
    )

    @RegexTest(
        "   §fCleanup§7: §e0.3%",
        "   §fCleanup§7: §b2 §4§l§7 x1",
    )
    val cleanUpPattern by farmingSB.pattern(
        "cleanup",
        "\\s*(?:§.)*Cleanup(?:§.)*: (?:§.)*.*",
    )

    @RegexTest(
        "   §fPasting§7: §e41.9%",
        "   §fBarn Pasting§7: §e10.2%",
    )
    val pastingPattern by farmingSB.pattern(
        "pasting",
        "\\s*(?:§.)*(?:Barn )?Pasting§7: (?:§.)*[\\d,.]+%?",
    )

    @RegexTest("Pelts: §5160")
    val peltsPattern by farmingSB.pattern(
        "pelts",
        "(?:§.)*Pelts: (?:§.)*(?<pelts>[\\d,]+).*",
    )

    @RegexTest("Tracker Mob Location:")
    val mobLocationPattern by farmingSB.pattern(
        "moblocation",
        "(?:§.)*Tracker Mob Location:",
    )
    val jacobsContestPattern by farmingSB.pattern(
        "jacobscontest",
        "§eJacob's Contest",
    )

    @RegexTest("   §aPlot §7- §b3 §4§l§7 x8")
    val plotPattern by farmingSB.pattern(
        "plot",
        "\\s*§aPlot §7-.*",
    )

    // mining
    private val miningSB = scoreboardGroup.group("mining")

    @RegexTest(
        "§2᠅ §fMithril§f: §235,448",
        "§d᠅ §fGemstone§f: §d36,758",
        "§b᠅ §fGlacite§f: §b29,537",
        "§2᠅ §fMithril Powder§f: §235,448",
        "§d᠅ §fGemstone Powder§f: §d36,758",
        "§b᠅ §fGlacite Powder§f: §b29,537",
    )
    val powderPattern by miningSB.pattern(
        "powder",
        "(?:§.)*᠅ §.(?<type>Gemstone|Mithril|Glacite)(?: Powder)?(?:§.)*:? (?:§.)*(?<amount>[\\d,.]*)",
    )

    val windCompassPattern by miningSB.pattern(
        "windcompass",
        "§9Wind Compass",
    )

    @RegexTest("  ≈")
    val windCompassArrowPattern by miningSB.pattern(
        "windcompassarrow",
        "\\s*(?:§.|[⋖⋗≈])+\\s*(?:§.|[⋖⋗≈])*\\s*",
    )

    @RegexTest(
        "Event: §6§LRAFFLE",
        "Event: §C§LGOBLIN RAID",
        "Event: §B§LMITHRIL GOURMAND",
    )
    val miningEventPattern by miningSB.pattern(
        "miningevent",
        "Event: §.§[lL].*",
    )

    @RegexTest("Zone: §bGoblin Burrows")
    val miningEventZonePattern by miningSB.pattern(
        "miningeventzone",
        "Zone: §.*",
    )

    @RegexTest(
        "Find tickets on the",
        "ground and bring them",
        "to the raffle box",
    )
    val raffleUselessPattern by miningSB.pattern(
        "raffleuseless",
        "Find tickets on the|ground and bring them|to the raffle box",
    )

    @RegexTest("Tickets: §a8 §7(17.4%)")
    val raffleTicketsPattern by miningSB.pattern(
        "raffletickets",
        "Tickets: §a\\d+ §7\\(\\d+(?:\\.\\d)?%\\)",
    )

    @RegexTest("Pool: §646")
    val rafflePoolPattern by miningSB.pattern(
        "rafflepool",
        "Pool: §6\\d+",
    )
    val mithrilUselessPattern by miningSB.pattern(
        "mithriluseless",
        "§7Give Tasty Mithril to Don!",
    )

    @RegexTest(
        "Remaining: §a80 Tasty Mithril",
        "Remaining: §aFULL",
    )
    val mithrilRemainingPattern by miningSB.pattern(
        "mithrilremaining",
        "Remaining: §a(?:\\d+ Tasty Mithril|FULL)",
    )

    @RegexTest("Your Tasty Mithril: §c70 §a(+70)")
    val mithrilYourMithrilPattern by miningSB.pattern(
        "mithrilyourmithril",
        "Your Tasty Mithril: §c\\d+.*",
    )

    @RegexTest(
        "Nearby Players: §a0",
        "Nearby Players: §a1",
        "Nearby Players: §a5 §cMAX",
        "Nearby Players: §cN/A",
    )
    val nearbyPlayersPattern by miningSB.pattern(
        "nearbyplayers",
        "Nearby Players: §.(?:\\d+|N/A)(?: §cMAX)?",
    )
    val goblinUselessPattern by miningSB.pattern(
        "goblinguseless",
        "§7Kill goblins!",
    )

    @RegexTest(
        "Remaining: §a1 goblin",
        "Remaining: §a2 goblins",
    )
    val remainingGoblinPattern by miningSB.pattern(
        "remaininggoblin",
        "Remaining: §a\\d+ goblins?",
    )

    @RegexTest("Your kills: §c85 ☠")
    val yourGoblinKillsPattern by miningSB.pattern(
        "yourgoblin",
        "Your kills: §c\\d+ ☠(?: §a\\(\\+\\d+\\))?",
    )

    @RegexTest("§7§lNot started.§7§l..")
    val mineshaftNotStartedPattern by miningSB.pattern(
        "mineshaft.notstarted",
        "(?:§.)*Not started.*",
    )

    @RegexTest("Event Bonus: §6+4")
    val fortunateFreezingBonusPattern by miningSB.pattern(
        "fortunatefreezing.bonus",
        "Event Bonus: §6\\+\\d+${SkyblockStat.MINING_FORTUNE.hypixelIcon}",
    )

    @RegexTest(
        "Fossil Dust: §f3,281 §e(+1)",
        "Fossil Dust: 405 §e(+1)",
    )
    val fossilDustPattern by miningSB.pattern(
        "fossildust",
        "Fossil Dust: (?:§f)*[\\d.,]+.*",
    )

    // combat
    private val combatSB = scoreboardGroup.group("combat")
    val magmaChamberPattern by combatSB.pattern(
        "magmachamber",
        "Magma Chamber",
    )

    @RegexTest("§7Boss: §c45%")
    val magmaBossPattern by combatSB.pattern(
        "magmaboss",
        "§7Boss: §[c6e]\\d+%",
    )
    val damageSoakedPattern by combatSB.pattern(
        "damagesoaked",
        "§7Damage Soaked:",
    )
    val killMagmasPattern by combatSB.pattern(
        "killmagmas",
        "§6Kill the Magmas:",
    )

    @RegexTest(
        "§a▎▎▎▎▎§7▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎",
        "§a§7▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎▎",
    )
    val killMagmasDamagedSoakedBarPattern by combatSB.pattern(
        "killmagmasbar",
        "(?:(?:§.)*▎+)+.*",
    )

    @RegexTest(
        "§cThe boss is reforming!",
        "§cThe boss is forming!",
    )
    val reformingPattern by combatSB.pattern(
        "magmareforming",
        "§cThe boss is (?:re)?forming!",
    )
    val bossHealthPattern by combatSB.pattern(
        "magmabosshealth",
        "§7Boss Health:",
    )

    @RegexTest("§e389.6k§f/§a10M§c")
    val bossHealthBarPattern by combatSB.pattern(
        "magmabosshealthbar",
        "§.[\\w,.]+§f/§a10M§c${SkyblockStat.HEALTH.hypixelIcon}",
    )

    @RegexTest(
        "Dragon HP: §a2,317,156 §c",
        "Dragon HP: §a8,612,684 §c",
    )
    val bossHPPattern by combatSB.pattern(
        "bosshp",
        "(?:Protector|Dragon) HP: §a[\\d,.]* §c${SkyblockStat.HEALTH.hypixelIcon}",
    )

    @RegexTest(
        "Your Damage: §c0",
        "Your Damage: §c439,753.6",
    )
    val bossDamagePattern by combatSB.pattern(
        "bossdamage",
        "Your Damage: §c[\\d,.]+",
    )
    val slayerQuestPattern by combatSB.pattern(
        "slayerquest",
        "Slayer Quest",
    )

    // misc
    private val miscSB = scoreboardGroup.group("misc")

    @RegexTest("Dragon Essence: §d2,442")
    val essencePattern by miscSB.pattern(
        "essence",
        "\\s*.*Essence: §.(?<essence>-?\\d+(?::?,\\d{3})*(?:\\.\\d+)?)",
    )

    @RegexTest(" §e§l⚡ §cRedstone: §e§b4%")
    val redstonePattern by miscSB.pattern(
        "redstone",
        "\\s*(?:§.)*⚡ §cRedstone: (?:§.)*\\d+%",
    )

    @RegexTest(" §a✌ §7(§a9§7/20)")
    val visitingPattern by miscSB.pattern(
        "visiting",
        "\\s*§a✌ §7\\(§.\\d+(?:§.)?/\\d+(?:§.)?\\)",
    )

    @RegexTest(
        "Flight Duration: §a202:46:12",
        "Flight Duration: §a2:09:29",
    )
    val flightDurationPattern by miscSB.pattern(
        "flightduration",
        "\\s*Flight Duration: §a(?::?\\d{1,3})*",
    )

    @RegexTest("Challenge: §6Force")
    val dojoChallengePattern by miscSB.pattern(
        "dojochallenge",
        "(?:§.)*Challenge: (?:§.)*(?<challenge>.+)",
    )

    @RegexTest("Difficulty: §aEasy")
    val dojoDifficultyPattern by miscSB.pattern(
        "dojodifficulty",
        "(?:§.)*Difficulty: (?:§.)*(?<difficulty>.+)",
    )

    @RegexTest(
        "Points: §a0",
        "Points: §a10 §7(§a+§a10§7)",
    )
    val dojoPointsPattern by miscSB.pattern(
        "dojopoints",
        "(?:§.)*Points: (?:§.)*[\\w.]+.*",
    )

    @RegexTest(
        "Time: §a20s",
        "Time: §a7s §7(§a0s§7)",
    )
    val dojoTimePattern by miscSB.pattern(
        "dojotime",
        "(?:§.)*Time: (?:§.)*[\\w.]+.*",
    )

    @RegexTest(
        "Objective",
        "Objective §a§l⬇",
    )
    val objectivePattern by miscSB.pattern(
        "objective",
        "(?:§.)*(?:Objective|Quest).*",
    )

    @RegexTest("Queued: §aThe Catacombs")
    val queuePattern by miscSB.pattern(
        "queued",
        "Queued:.*",
    )

    @RegexTest("Tier: §eFloor VI")
    val queueTierPattern by miscSB.pattern(
        "queuetier",
        "Tier: §e.*",
    )

    @RegexTest("Position: §b#2 §fSince: §a00:01")
    val queuePositionPattern by miscSB.pattern(
        "queueposition",
        "Position: (?:§.)*#\\d+ (?:§.)*Since: .*",
    )

    val queueWaitingForLeaderPattern by miscSB.pattern(
        "queuewaitingforleader",
        "§aWaiting on party leader!",
    )

    @RegexTest(
        "§d5th Anniversary§f 167:59:54",
        "§bCentury Raffle§f 124:00:00",
    )
    val anniversaryPattern by miscSB.pattern(
        "anniversary",
        "(?:§d\\d+(?:st|nd|rd|th) Anniversary|§bCentury Raffle)§f (?:\\d|:)+",
    )

    // this thirdObjectiveLinePattern includes all those weird objective lines that go into a third (and fourth) scoreboard line
    @RegexTest(
        "§eProtect Elle §7(§a98%§7)",
        "§fFish 1 Flyfish §c✖",
        "§fFish 1 Skeleton Fish §c✖",
        "  §7(§e1§7/§a100§7)",
    )
    @Suppress("MaxLineLength")
    val thirdObjectiveLinePattern by miscSB.pattern(
        "thirdobjectiveline",
        "§eProtect Elle §7\\(§.\\d+%§7\\)|\\s*§.\\(§.[\\w,.]+§.\\/§.[\\w,.]+§.\\)|§f Mages.*|§f Barbarians.*|§edefeat Kuudra|§eand stun him|§.Fish \\d .*[fF]ish §.[✖✔]",
    )

    // collection of lines that just randomly exist and I have no clue how on earth to effectively remove them
    @RegexTest(
        "§eKill 100 Automatons",
        "§eMine 10 Rubies",
        "§eFind a Jungle Key",
        "§eFind the 4 Missing Pieces",
        "§eTalk to the Goblin King",
        "§eBring items to Moby",
        " Glowing Mushroom §8x8",
    )
    @Suppress("MaxLineLength")
    val wtfAreThoseLinesPattern by miscSB.pattern(
        "wtfarethoselines",
        "§eMine \\d+ .*|§eKill 100 Automatons|§eFind a Jungle Key|§eFind the \\d+ Missing Pieces?|§eTalk to the Goblin King|§eBring items to Moby| Glowing Mushroom §8x\\d",
    )
    val darkAuctionCurrentItemPattern by miscSB.pattern(
        "darkauction.currentitem",
        "Current Item:",
    )

    // events
    private val eventsSB = scoreboardGroup.group("events")

    @RegexTest("§aTraveling Zoo§f 43:41")
    val travelingZooPattern by eventsSB.pattern(
        "travelingzoo",
        "§aTraveling Zoo§f \\d*:\\d+",
    )

    @RegexTest("§dNew Year Event!§f 17:53")
    val newYearPattern by eventsSB.pattern(
        "newyear",
        "§dNew Year Event!§f \\d*:?\\d+",
    )

    @RegexTest("§6Spooky Festival§f 50:54")
    val spookyPattern by eventsSB.pattern(
        "spooky",
        "§6Spooky Festival§f \\d*:?\\d+",
    )

    @RegexTest("Event Start: §a2:38")
    val winterEventStartPattern by eventsSB.pattern(
        "wintereventstart",
        "(?:§.)*Event Start: §.[\\d:]+$",
    )

    @RegexTest("Next Wave: §a§aSoon!")
    val winterNextWavePattern by eventsSB.pattern(
        "wintereventnextwave",
        "(?:§.)*Next Wave: (?:§.)*(?:[\\d:]+|Soon!)",
    )

    @RegexTest("§cWave 5")
    val winterWavePattern by eventsSB.pattern(
        "wintereventwave",
        "(?:§.)*Wave \\d+",
    )

    @RegexTest(
        "Magma Cubes Left: §c-4",
        "Magma Cubes Left: §c3",
    )
    val winterMagmaLeftPattern by eventsSB.pattern(
        "wintereventmagmaleft",
        "(?:§.)*Magma Cubes Left: §.-?\\d+",
    )

    @RegexTest("Your Total Damage: §c13,804 §e(#")
    val winterTotalDmgPattern by eventsSB.pattern(
        "wintereventtotaldmg",
        "(?:§.)*Your Total Damage: §.[\\d+,.]+.*$",
    )

    @RegexTest("Your Cube Damage: §c303")
    val winterCubeDmgPattern by eventsSB.pattern(
        "wintereventcubedmg",
        "(?:§.)*Your Cube Damage: §.[\\d+,.]+$",
    )

    // rift
    private val riftSB = scoreboardGroup.group("rift")

    @RegexTest(" §fRift Dimension")
    val riftDimensionPattern by riftSB.pattern(
        "dimension",
        "\\s*(?:§f)?Rift Dimension",
    )
    val riftHotDogTitlePattern by riftSB.pattern(
        "hotdogtitle",
        "§6Hot Dog Contest",
    )

    @RegexTest("Eaten: §c2/50")
    val riftHotDogEatenPattern by riftSB.pattern(
        "hotdogeaten",
        "Eaten: §.\\d+/\\d+",
    )

    @RegexTest(
        "Time spent sitting",
        "with Ävaeìkx: §a32m15s",
    )
    val riftAveikxPattern by riftSB.pattern(
        "aveikx",
        "Time spent sitting|with Ävaeìkx: .*",
    )

    @RegexTest("Hay Eaten: §e2,477/3,000")
    val riftHayEatenPattern by riftSB.pattern(
        "hayeaten",
        "Hay Eaten: §.[\\d,.]+/[\\d,.]+",
    )

    @RegexTest("Clues: §a0/8")
    val cluesPattern by riftSB.pattern(
        "clues",
        "Clues: §.\\d+/\\d+",
    )

    @RegexTest(
        "§eFirst Up",
        "Find and talk with Barry",
    )
    val barryProtestorsQuestlinePattern by riftSB.pattern(
        "protestors.quest",
        "§eFirst Up|Find and talk with Barry",
    )

    @RegexTest("Protestors handled: §b5/7")
    val barryProtestorsHandledPattern by riftSB.pattern(
        "protestors.handled",
        "Protestors handled: §b\\d+\\/\\d+",
    )

    val timeSlicedPattern by riftSB.pattern(
        "timesliced",
        "§c§lTIME SLICED!",
    )

    @RegexTest(" Big damage in: §d2m 59s")
    val bigDamagePattern by riftSB.pattern(
        "bigdamage",
        "\\s*Big damage in: §d[\\w\\s]+",
    )

    private val carnivalSB = scoreboardGroup.group("carnival")

    @RegexTest(
        "§eCarnival§f 85:33:57",
        "§eCarnival§f 118:41:05",
    )
    val carnivalPattern by carnivalSB.pattern(
        "carnival",
        "§eCarnival§f \\d+(?::\\d+)*",
    )

    @RegexTest(
        "§3§lCatch a Fish",
        "§6§lFruit Digging",
        "§c§lZombie Shootout",
    )
    val carnivalTasksPattern by carnivalSB.pattern(
        "tasks",
        "§.§l(?:Catch a Fish|Fruit Digging|Zombie Shootout)",
    )

    @RegexTest(
        "§fCarnival Tokens: §e129",
        "§fCarnival Tokens: §e1,031",
    )
    val carnivalTokensPattern by carnivalSB.pattern(
        "tokens",
        "(?:§f)*Carnival Tokens: §e[\\d,]+",
    )

    @RegexTest("§fFruits: §a2§7/§c10")
    val carnivalFruitsPattern by carnivalSB.pattern(
        "fruits",
        "(?:§f)?Fruits: §.\\d+§./§.\\d+",
    )

    @RegexTest(
        "§fScore: §e600 §6(+300)",
        "§fScore: §e600",
    )
    val carnivalScorePattern by carnivalSB.pattern(
        "score",
        "(?:§f)?Score: §.\\d+.*",
    )

    @RegexTest("§fCatch Streak: §a0")
    val carnivalCatchStreakPattern by carnivalSB.pattern(
        "catchstreak",
        "(?:§f)?Catch Streak: §.\\d+",
    )

    @RegexTest(
        "§fAccuracy: §a81.82%",
        "§fAccuracy: §a81%",
    )
    val carnivalAccuracyPattern by carnivalSB.pattern(
        "accuracy",
        "(?:§f)?Accuracy: §.\\d+(?:\\.\\d+)?%",
    )

    @RegexTest("§fKills: §a8")
    val carnivalKillsPattern by carnivalSB.pattern(
        "kills",
        "(?:§f)?Kills: §.\\d+",
    )

    // Galatea
    private val galateaSB = scoreboardGroup.group("galatea")

    @RegexTest(
        "Whispers: §3141§b (+1)",
        "Whispers: §317.5k§b (+50)",
        "§fWhispers: §317k§b (+40)",
        "§fWhispers: §64.2k§b (+44)",
    )
    val whispersPattern by galateaSB.pattern(
        "whispers",
        "(?:§f)?Whispers: §[36][\\w,.]+.*",
    )

    @RegexTest(
        "    §aHOTF§f: §a28k§3.7k§b (+35)",
        "    §aHOTF§f: §a28k§9 (+29 Exp)",
    )
    val hotfPattern by galateaSB.pattern(
        "hotf",
        "\\s*§aHOTF§f: §a[\\w,.]+.*",
    )

    @RegexTest("§eAgatha's Contest §a5m28s")
    val agathasContestPattern by galateaSB.pattern(
        "agathas-contest",
        "§eAgatha's Contest §a.*",
    )

    @RegexTest("§eMiria's Contest §a0m35s")
    val miriasContestPattern by galateaSB.pattern(
        "mirias-contest",
        "§eMiria's Contest §a.*",
    )

    // Safari
    private val safariSB = scoreboardGroup.group("safari")

    @RegexTest(
        "Captured Mobs: §e0",
        "Captured Mobs: §e14",
    )
    val capturedMobsPattern by safariSB.pattern(
        "captured-mobs",
        "Captured Mobs: §e(?<capturedMobs>\\d+)",
    )

    /**
     * Sometimes when the scoreboard updates, it only updates half way,
     * causing some lines to become mixed with other lines -> broken.
     * This should already get handled fine but sometimes these errors still occur with some lines way too often.
     * This pattern is to catch those lines.
     */
    @RegexTest(
        " §e§l⚡ §cRedston",
        "      §ce: §e§b0%",
        "Starting in: §a0 §c1:55",
        "§2᠅ §fMithril§f:§695",
        "§d᠅ §fGemstone§f",
        "§d᠅ §fGemstone§f§e(+1)",
    )
    val brokenPatterns by patternGroup.list(
        "broken",
        "\\s*§.§l⚡ §cRedston",
        "\\s*§ce: §e§b\\d+%",
        "\\s*Starting in: §a0 §c[\\d:]+",
        "(?:§.)*᠅ §.(?<type>Gemstone|Mithril|Glacite)(?: Powder)?.*",
    )

    // Lines from the tablist
    private val tablistGroup = patternGroup.group("tablist-no-color")

    @RegexTest(" Ends In: 27h")
    val eventTimeEndsPattern by tablistGroup.pattern(
        "eventtime",
        "\\s+Ends In: (?<time>.*)",
    )

    @RegexTest(" Starts In: 7h")
    val eventTimeStartsPattern by tablistGroup.pattern(
        "eventtimestarts",
        "\\s+Starts In: (?<time>.*)",
    )
}
