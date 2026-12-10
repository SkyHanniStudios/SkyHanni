package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launchCoroutine
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvents
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.config.ConfigGuiManager
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.arguments.LorenzVecArgumentType
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.data.HypixelData
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.repo.ChatProgressUpdates
import at.hannibal2.skyhanni.events.GuiKeyPressEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.events.mining.OreMinedEvent
import at.hannibal2.skyhanni.features.garden.GardenNextJacobContest
import at.hannibal2.skyhanni.features.garden.visitor.GardenVisitorColorNames
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi.getBazaarData
import at.hannibal2.skyhanni.features.mining.OreBlock
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockStateAt
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getNpcPriceOrNull
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getRawCraftCostOrNull
import at.hannibal2.skyhanni.utils.ItemPriceUtils.isAuctionHouseItem
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemRarityOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getRawBaseStats
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullOwner
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzDebug
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.ReflectionUtils.makeAccessible
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.InventoryCompat
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.getCompoundOrDefault
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.addLine
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.mojang.blaze3d.platform.InputConstants
//? if >= 26.4 {
import com.mojang.serialization.Lifecycle
import net.minecraft.client.core.registries.ClientRegistries
import net.minecraft.client.gui.components.debug.DebugGroup
//? }
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer
//? if < 26.4
//import net.minecraft.client.gui.components.debug.DebugScreenEntries
import net.minecraft.client.gui.components.debug.DebugScreenEntry
//? if >= 26.4 {
import net.minecraft.core.RegistrationInfo
import net.minecraft.core.WritableRegistry
//? }
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.Identifier
//? if >= 26.4 {
import net.minecraft.resources.ResourceKey
import net.minecraft.server.packs.repository.KnownPack
//? }
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.LevelChunk
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Type
import org.objectweb.asm.tree.AnnotationNode
import org.objectweb.asm.tree.ClassNode
import org.spongepowered.asm.mixin.Mixin
import java.util.Locale
//? if >= 26.4
import java.util.Optional
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object SkyHanniDebugsAndTests {

    private val config get() = DevApi.config
    private val debugConfig get() = config.debug

    var displayLine: String? = null
    private var displayList = emptyList<Renderable>()

    //~ if < 26.4 '(registry: WritableRegistry<DebugScreenEntry>)' -> '()'
    private fun registerDebugScreens(registry: WritableRegistry<DebugScreenEntry>) {
        //~ if < 26.4 'registerDebugScreenEntry(registry, ' -> 'registerDebugScreenEntry('
        registerDebugScreenEntry(registry, "current_area", SkyBlockUtils::inSkyBlock) {
            add("[SkyHanni] Current Area: ${HypixelData.skyBlockArea}")
            add("[SkyHanni] Graph Area: ${SkyBlockUtils.graphArea}")
        }

        // TODO can we rename this to ore_block?
        //~ if < 26.4 'registerDebugScreenEntry(registry, ' -> 'registerDebugScreenEntry('
        registerDebugScreenEntry(registry, "targeted_oreblock", SkyBlockUtils::inSkyBlock) {
            BlockUtils.getTargetedBlockAtDistance(50.0).let { pos ->
                OreBlock.getByStateOrNull(pos.getBlockStateAt())?.let { ore ->
                    add("[SkyHanni] Looking at: ${ore.name} (${pos.toCleanString()})")
                }
            }
        }

        //~ if < 26.4 'registerDebugScreenEntry(registry, ' -> 'registerDebugScreenEntry('
        registerDebugScreenEntry(registry, "test", { !displayLine.isNullOrBlank() }) {
            add("[SkyHanni Test] $displayLine")
        }
    }

    //? if < 26.4 {
    /*init {
        registerDebugScreens()
    }
    *///? } else {
    @JvmStatic
    fun registerDebugScreensFromHook(registry: WritableRegistry<DebugScreenEntry>) = registerDebugScreens(registry)
    //? }

    private fun run(compound: CompoundTag, text: String) {
        print("$text'$compound'")
        for (s in compound.keySet()) {
            val element = compound.getCompoundOrDefault(s)
            run(element, "$text  ")
        }
    }

    private fun print(text: String) {
        LorenzDebug.log(text)
    }

    private fun readMixinTargets(mixinClass: String): List<String> {
        val resource = "${mixinClass.replace(".", "/")}.class"
        val classNode = ClassNode()
        javaClass.classLoader.getResourceAsStream(resource).use { input ->
            requireNotNull(input) { "Could not load mixin class resource $resource" }
            ClassReader(input).accept(classNode, 0)
        }
        val mixinDescriptor = Type.getDescriptor(Mixin::class.java)
        return (classNode.visibleAnnotations.orEmpty() + classNode.invisibleAnnotations.orEmpty())
            .filter { it.desc == mixinDescriptor }
            .flatMap { it.mixinTargets() }
    }

    private fun AnnotationNode.mixinTargets(): List<String> = buildList {
        values.orEmpty()
            .chunked(2)
            .forEach { (name, value) ->
                when (name) {
                    "targets" -> addAll(value.asListOf<String>())
                    "value" -> addAll(value.asListOf<Type>().map { it.className })
                }
            }
    }

    private inline fun <reified T> Any?.asListOf(): List<T> = (this as? List<*>).orEmpty().filterIsInstance<T>()

    private var testLocation: LorenzVec? = null

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        testLocation?.let {
            event.drawWaypointFilled(it, LorenzColor.WHITE.toColor())
            event.drawDynamicText(it, "Debug Test", 1.5)
        }
    }

    private fun waypoint(location: LorenzVec? = null, pathfind: Boolean = false) {
        SoundUtils.playBeepSound()

        if (location == null) {
            testLocation = null
            ChatUtils.chat("reset test waypoint")
            IslandGraphs.stopNavigation()
            return
        }

        testLocation = location
        if (pathfind) {
            IslandGraphs.pathFind(location, "/shtestwaypoint", condition = { true })
        }
        ChatUtils.chat("set test waypoint")
    }

    private fun testCommand(args: Array<String>) {
        CoroutineSettings("shtest command").launchCoroutine {
            asyncTest(args)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    private fun asyncTest(args: Array<String>) {
        ChatUtils.chat("§fTest successful!")

        val group = ChatProgressUpdates.category("Test")
        group.enabled = true
        val progress = group.start("a")
        progress.update("b")
        progress.end("c")
    }

    private val FIND_NULL_BLOCKED_NAMES = setOf(
        "TRUE", "FALSE", "SIZE", "MIN_VALUE", "MAX_VALUE", "BYTES",
        "POSITIVE_INFINITY", "NEGATIVE_INFINITY", "NaN", "MIN_NORMAL",
    )

    private fun findNull(obj: Any, path: String) {
        if (obj.javaClass.isEnum) return
        for (field in obj.javaClass.fields) {
            if (field.name in FIND_NULL_BLOCKED_NAMES) continue
            if (obj is Position && field.name == "internalName") continue
            val value = field.get(obj)
            val newName = "$path.${field.name}"
            if (value == null) println("config null at $newName")
            else findNull(value, newName)
        }
    }

    private fun resetConfig() {
        // saving old config state
        SkyHanniMod.configManager.saveConfig(ConfigFileType.FEATURES, "reload config manager", now = true)
        SkyHanniMod.configManager.saveConfig(ConfigFileType.SACKS, "reload config manager", now = true)
        SkyHanniMod.configManager.saveConfig(ConfigFileType.PETS, "reload config manager", now = true)
        Thread {
            Thread.sleep(500)
            SkyHanniMod.configManager.disableSaving()

            // initializing a new config manager, calling firstLoad, and setting it as the config manager in use.
            val configManager = ConfigManager()
            configManager.firstLoad()
            SkyHanniMod::class.java.enclosingClass.getDeclaredField("configManager").makeAccessible()
                .set(SkyHanniMod, configManager)

            // resetting the MoulConfigProcessor in use
            ConfigGuiManager.editor = null
            ChatUtils.chat("Reset the config manager!")
        }.start()
    }

    private fun testGardenVisitors() {
        if (displayList.isNotEmpty()) {
            displayList = emptyList()
            return
        }

        var errors = 0

        displayList = buildList {
            for (item in GardenVisitorColorNames.visitorMap) {
                val name = item.key

                addLine {
                    val coloredName = GardenVisitorColorNames.getColoredName(name)
                    addString("$coloredName§7 (")

                    for (itemName in item.value.needItems) {
                        try {
                            val internalName = NeuInternalName.fromItemName(itemName)
                            addItemStack(internalName.getItemStack())
                        } catch (_: Error) {
                            ChatUtils.debug("itemName '$itemName' is invalid for visitor '$name'")
                            errors++
                        }
                    }
                    if (item.value.needItems.isEmpty()) {
                        addString("Any")
                    }
                    addString("§7) ")
                }
            }
        }

        if (errors == 0) {
            ChatUtils.debug("Test garden visitor renderer: no errors")
        } else {
            ChatUtils.debug("Test garden visitor renderer: $errors errors")
        }
    }

    private fun reloadListeners() {
        val modules = SkyHanniMod.modules
        for (original in modules.toMutableList()) {
            val javaClass = original.javaClass
            val simpleName = javaClass.simpleName
            SkyHanniEvents.unregister(original)
            println("Unregistered listener $simpleName")
            modules.remove(original)
            modules.add(original)
            SkyHanniEvents.register(original)
            println("Registered listener $simpleName")
        }
        ChatUtils.chat("Reloaded ${modules.size} listener classes.")
    }

    private fun stopListeners() {
        ChatUtils.clickableChat(
            "§cAre you sure you want to stop all listeners? Doing this will make most features not work.",
            onClick = {
                val modules = SkyHanniMod.modules
                for (original in modules.toMutableList()) {
                    val javaClass = original.javaClass
                    val simpleName = javaClass.simpleName
                    SkyHanniEvents.unregister(original)
                    println("Unregistered listener $simpleName")
                }
                ChatUtils.clickableChat(
                    "Stopped ${modules.size} listener classes. " +
                        "If you want to re-enable them, run /shreloadlisteners or click this message.",
                    onClick = ::reloadListeners,
                )
            },
        )
    }

    private var lastManualContestDataUpdate = SimpleTimeMark.farPast()

    private fun resetContestData() {
        if (lastManualContestDataUpdate.passedSince() < 30.seconds) {
            ChatUtils.userError("§cYou already reset Jacob's Contest data recently!")
            return
        }
        lastManualContestDataUpdate = SimpleTimeMark.now()

        GardenNextJacobContest.resetContestData(true)
    }

    private fun copyLocation(parameter: String? = null) {
        val location = LocationUtils.playerLocation().add(0.001, 0.001, 0.001).roundTo(1)
        val (clipboard, format) = formatLocation(location, parameter)
        OSUtils.copyToClipboard(clipboard)
        ChatUtils.chat("Copied the current location to clipboard ($format format)!", replaceSameMessage = true)
    }

    private fun formatLocation(location: LorenzVec, parameter: String?): Pair<String, String> {
        val localFormat = location.toLocalFormat()
        return when (parameter) {
            "json" -> location.asStoredString() to "json"
            "pathfind" -> "`/shtestwaypoint $localFormat pathfind`" to "pathfind"
            "navigate" -> "`/shnavigate $localFormat`" to "navigate"
            else -> "LorenzVec(${location.x}, ${location.y}, ${location.z})" to "LorenzVec"
        }
    }

    private fun registerDebugScreenEntry(
        //? if >= 26.4
        registry: WritableRegistry<DebugScreenEntry>,
        name: String,
        condition: () -> Boolean = { true },
        lineBuilder: MutableList<String>.() -> Unit,
    ) {
        val id = Identifier.fromNamespaceAndPath("skyhanni", name)
        //? if >= 26.4
        val key = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, id)
        //~ if < 26.4 'registry.register(' -> 'DebugScreenEntries.register('
        registry.register(
            //~ if < 26.4 'key,' -> 'id,'
            key,
            object : DebugScreenEntry {
                override fun display(
                    displayer: DebugScreenDisplayer,
                    level: Level?,
                    clientChunk: LevelChunk?,
                    serverChunk: LevelChunk?,
                ) {
                    if (level == null || !condition()) return
                    //? if >= 26.4
                    val group = DebugGroup.Builder.titled(id.path).build()
                    //~ if < 26.4 'addToGroup(group, ' -> 'addToGroup(id, '
                    displayer.addToGroup(group, buildList(lineBuilder))
                }

                override fun isAllowed(reducedDebugInfo: Boolean) = true
            },
            //? if >= 26.4 {
            RegistrationInfo(
                Optional.of(KnownPack("skyhanni", name, SkyHanniMod.VERSION)),
                Lifecycle.stable()
            )
            //? }
        )
    }

    private var skinId: String? = null
    private var skinIdTime: SimpleTimeMark = SimpleTimeMark.farPast()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiKeyPress(event: GuiKeyPressEvent) {
        if (debugConfig.copyCosmeticsSkullData.isKeyHeld()) {
            val stack = event.stackUnderCursor ?: return
            copyCosmeticsData(stack)
        }
        if (debugConfig.copyInternalName.isKeyHeld()) {
            val stack = event.stackUnderCursor ?: return
            copyInternalName(stack)
        }
    }

    private fun copyInternalName(stack: SafeItemStack) {
        val internalName = stack.getInternalNameOrNull() ?: return
        val rawInternalName = internalName.asString()
        OSUtils.copyToClipboard(rawInternalName)
        ChatUtils.chat("§eCopied internal name §7$rawInternalName §eto the clipboard!")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowInternalName(event: ToolTipTextEvent) {
        if (!debugConfig.showInternalName) return
        val itemStack = event.itemStack
        val internalName = itemStack.getInternalName()
        if ((internalName == NeuInternalName.NONE) && !debugConfig.showEmptyNames) return
        event.toolTip.add("Internal Name: '${internalName.asString()}'")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun showItemRarity(event: ToolTipTextEvent) {
        if (!debugConfig.showItemRarity) return
        val itemStack = event.itemStack

        val rarity = itemStack.getItemRarityOrNull()
        event.toolTip.add("Item rarity: $rarity")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun showItemCategory(event: ToolTipTextEvent) {
        if (!debugConfig.showItemCategory) return
        val itemStack = event.itemStack

        val category = itemStack.getItemCategoryOrNull()?.name ?: "UNCLASSIFIED"
        event.toolTip.add("Item category: $category")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowNpcPrice(event: ToolTipTextEvent) {
        if (!debugConfig.showNpcPrice) return
        val internalName = event.itemStack.getInternalNameOrNull() ?: return

        val npcPrice = internalName.getNpcPriceOrNull() ?: return
        event.toolTip.add("§7NPC price: ${npcPrice.addSeparators()}")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowBaseStats(event: ToolTipTextEvent) {
        if (!debugConfig.showBaseValues) return
        val internalName = event.itemStack.getInternalNameOrNull() ?: return

        val stats = internalName.getRawBaseStats()
        if (stats.isEmpty()) return

        event.toolTip.add("§7Base stats:")
        for ((name, value) in stats) {

            event.toolTip.add("§7$name: $value")
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowCraftPrice(event: ToolTipTextEvent) {
        if (!debugConfig.showCraftPrice) return
        val price = event.itemStack.getInternalNameOrNull()?.getRawCraftCostOrNull() ?: return

        event.toolTip.add("§7Craft price: ${price.addSeparators()}")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowBzPrice(event: ToolTipTextEvent) {
        if (!debugConfig.showBZPrice) return
        val internalName = event.itemStack.getInternalNameOrNull() ?: return

        val data = internalName.getBazaarData() ?: return
        val instantSellPrice = data.instantSellPrice
        val instantBuyPrice = data.instantBuyPrice

        event.toolTip.add("§7BZ instantSellPrice: ${instantSellPrice.addSeparators()}")
        event.toolTip.add("§7BZ instantBuyPrice: ${instantBuyPrice.addSeparators()}")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowBinPrice(event: ToolTipTextEvent) {
        if (!debugConfig.showBinPrice) return
        val internalName = event.itemStack.getInternalNameOrNull() ?: return
        if (!internalName.isAuctionHouseItem()) return

        val binPrice = internalName.getPrice()

        event.toolTip.add("§7Bin Price: ${binPrice.addSeparators()}")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowItemName(event: ToolTipTextEvent) {
        if (!debugConfig.showItemName) return
        val itemStack = event.itemStack
        val internalName = itemStack.getInternalName()
        if (internalName == NeuInternalName.NONE) {
            event.toolTip.add("Item name: no item.")
            return
        }
        val name = itemStack.repoItemName
        event.toolTip.add("Item name: '$name§7'")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiRenderOverlay() {
        // TODO: make this not tied to debug HUD
        if (!debugConfig.enabled || !MinecraftCompat.showDebugHud) return
        config.debugPos.renderRenderables(displayList, posLabel = "Test Display")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onOreMined(event: OreMinedEvent) {
        if (!debugConfig.oreEventMessages) return
        val originalOre = event.originalOre?.let { "$it " }.orEmpty()
        val extraBlocks = event.extraBlocks.map { "${it.key.name}: ${it.value}" }
        ChatUtils.debug("Mined: $originalOre(${extraBlocks.joinToString()})")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiRender() {
        if (debugConfig.copyCosmeticsSkullData == InputConstants.UNKNOWN) return
        val stack = InventoryCompat.stackUnderCursor() ?: return
        if (!stack.getCleanLore().any { it.contains("Right-click to preview!") }) return

        val internalName = stack.getInternalNameOrNull() ?: return
        skinId = internalName.asString()
        skinIdTime = SimpleTimeMark.now()
    }

    private fun copyCosmeticsData(stack: SafeItemStack) {
        if (!stack.`is`(Items.PLAYER_HEAD)) return
        val skinId = skinId ?: return
        if (skinIdTime.passedSince() > 2.minutes) return

        val skullTexture = stack.getSkullTexture()
        val skullOwner = stack.getSkullOwner() ?: "unknown"
        val skull = if (skullTexture != null) "\"$skullOwner:$skullTexture\"" else ""
        val skinColor = stack.cleanName.uppercase(Locale.getDefault()).replace(" ", "_")
        val formatted = "\"${skinId}_${skinColor}\": {\"ticks\": 1, \"textures\": [$skull]},"

        OSUtils.copyToClipboard(formatted)
        ChatUtils.chat("§eCopied cosmetic data to the clipboard!")
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "dev.debugEnabled", "dev.debug.enabled")
        event.move(3, "dev.showInternalName", "dev.debug.showInternalName")
        event.move(3, "dev.showEmptyNames", "dev.debug.showEmptyNames")
        event.move(3, "dev.showItemRarity", "dev.debug.showItemRarity")
        event.move(3, "dev.copyInternalName", "dev.debug.copyInternalName")
        event.move(3, "dev.showNpcPrice", "dev.debug.showNpcPrice")
        event.move(103, "dev.debug.raytracedOreblock", "dev.debug.rayTracedOreBlock")
    }

    @Suppress("LongMethod")
    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shresetconfig") {
            description = "Reloads the config manager and rendering processors of MoulConfig. " +
                "This §cWILL RESET §7your config, but also update the config files " +
                "(names, description, orderings and stuff)."
            category = CommandCategory.DEVELOPER_TEST
            simpleCallback {
                ChatUtils.clickableChat(
                    "§cTHIS WILL RESET YOUR SkyHanni CONFIG! Click here to proceed.",
                    onClick = { resetConfig() },
                    "§eClick to confirm.",
                    prefix = false,
                    oneTimeClick = true,
                )
            }
        }
        event.registerBrigadier("shversion") {
            description = "Prints the SkyHanni version in the chat"
            category = CommandCategory.DEVELOPER_DEBUG
            callback {
                val name = "SkyHanni ${SkyHanniMod.VERSION} on Minecraft ${PlatformUtils.MC_VERSION}"
                ChatUtils.chat("§eYou are using $name")
                OSUtils.copyToClipboard(name)
            }
        }
        event.registerBrigadier("shtestgardenvisitors") {
            description = "Test the garden visitor drop statistics"
            category = CommandCategory.DEVELOPER_DEBUG
            callback { testGardenVisitors() }
        }
        event.registerBrigadier("shcopyinternalname") {
            description = "Copies the internal name of the item in hand to the clipboard."
            category = CommandCategory.DEVELOPER_DEBUG
            callback {
                val hand = InventoryUtils.getItemInHand()
                if (hand == null) {
                    ChatUtils.userError("No item in hand!")
                } else {
                    val internalName = hand.getInternalName().asString()
                    OSUtils.copyToClipboard(internalName)
                    ChatUtils.chat("§eCopied internal name §7$internalName §eto the clipboard!")
                }
            }
        }
        event.registerBrigadier("shcopylocation") {
            description = "Copies the player location as LorenzVec format to the clipboard"
            category = CommandCategory.DEVELOPER_DEBUG
            literalCallback("json") {
                copyLocation("json")
            }
            literalCallback("pathfind") {
                copyLocation("pathfind")
            }
            literalCallback("navigate") {
                copyLocation("navigate")
            }
            simpleCallback {
                copyLocation()
            }
        }
        event.registerBrigadier("shtest") {
            description = "Unused test command."
            category = CommandCategory.DEVELOPER_TEST
            legacyCallbackArgs { testCommand(it) }
        }
        event.registerBrigadier("shfindnullconfig") {
            description = "Find config elements that are null and prints them into the console"
            category = CommandCategory.DEVELOPER_TEST
            simpleCallback {
                println("start null finder")
                findNull(SkyHanniMod.feature, "config")
                println("stop null finder")
            }
        }
        event.registerBrigadier("shtestwaypoint") {
            description = "Set a waypoint on that location"
            category = CommandCategory.DEVELOPER_TEST
            arg("waypoint", LorenzVecArgumentType.double()) { vec ->
                literalCallback("pathfind") {
                    waypoint(getArg(vec), true)
                }
                callback { waypoint(getArg(vec)) }

            }
            simpleCallback { waypoint() }
        }
        if (PlatformUtils.isDevEnvironment) {
            event.registerBrigadier("shstoplisteners") {
                description = "Unregistering all loaded event listeners"
                category = CommandCategory.DEVELOPER_TEST
                callback { stopListeners() }
            }
            event.registerBrigadier("shreloadlisteners") {
                description = "Reloads all event listeners again"
                category = CommandCategory.DEVELOPER_TEST
                callback { reloadListeners() }
            }
        }
        event.registerBrigadier("shresetcontestdata") {
            description = "Resets Jacob's Contest Data"
            category = CommandCategory.USERS_RESET
            callback { resetContestData() }
        }
        event.registerBrigadier("shwhereami") {
            description = "Print current island in chat"
            category = CommandCategory.USERS_BUG_FIX
            callback {
                if (SkyBlockUtils.inSkyBlock) {
                    ChatUtils.chat("§eYou are currently in ${SkyBlockUtils.currentIsland}.")
                } else if (SkyBlockUtils.onHypixel) {
                    ChatUtils.chat("§eYou are on Hypixel, but not in SkyBlock.")
                } else {
                    ChatUtils.chat("§eYou are not on Hypixel.")
                }
            }
        }
    }
}
