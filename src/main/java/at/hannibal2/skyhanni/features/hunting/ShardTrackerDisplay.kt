package at.hannibal2.skyhanni.features.hunting

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.enoughupdates.ItemResolutionQuery
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.other.SkyShardsExportData
import at.hannibal2.skyhanni.data.jsonobjects.other.SkyShardsExportJson
import at.hannibal2.skyhanni.events.GuiKeyPressEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.events.render.gui.GuiScreenOpenEvent
import at.hannibal2.skyhanni.features.inventory.attribute.AttributeShardsData
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemNameCompact
import at.hannibal2.skyhanni.utils.KeyboardManager.fullDisplayName
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.ResettableValue
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.compat.append
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import java.util.zip.GZIPInputStream
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@SkyHanniModule
object ShardTrackerDisplay {

    val config get() = SkyHanniMod.feature.hunting.shardTracker
    private fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled

    private val display = ResettableValue(::createRenderables)
    private val renderables by display
    private var invCurrentlyOpen = false
    private val trackedShards get() = ProfileStorageData.profileSpecific?.hunting?.trackedAttributeShards ?: mutableMapOf()

    @HandleEvent
    private fun onAttributeShardUpdate() = display.reset()

    @HandleEvent
    private fun onConfigLoad() = display.reset()

    @HandleEvent
    private fun onGuiScreenOpen(event: GuiScreenOpenEvent) {
        val isInventory = event.gui is ContainerScreen || event.gui is InventoryScreen
        if (invCurrentlyOpen == isInventory) return
        invCurrentlyOpen = isInventory
        display.reset()
    }

    private fun toggleShard(neuId: NeuInternalName) {
        if (!AttributeShardsData.isAttributeShard(neuId)) {
            ErrorManager.logErrorStateWithData(
                "Error Getting Attribute Shard",
                "$neuId is not a valid attribute shard"
            )
        }
        val id = neuId.asString()
        if (trackedShards.contains(id)) {
            trackedShards.remove(id)
        } else {
            trackedShards[id] = -1
        }
        display.reset()
    }

    private fun createRenderables(): List<Renderable>? {
        if (trackedShards.isEmpty()) return null
        val renderable = mutableListOf<Renderable>()
        for (shard in trackedShards) {
            val shardId = shard.key.toInternalName()
            val shardDisplayName = shardId.repoItemNameCompact.replace(" Shard", "")

            val shardName = AttributeShardsData.shardInternalNameToShardName(shardId)
            val amountInHuntingBox = AttributeShardsData.getAmountInHuntingBox(shardName)
            val amountUntilMax =
                if (shard.value == -1) AttributeShardsData.getAmountUntilMax(shardName) else shard.value

            val color =
                ColorUtils.blendRGB(LorenzColor.YELLOW, LorenzColor.GREEN, amountInHuntingBox, amountUntilMax).rgb
            val text = componentBuilder {
                withColor(ChatFormatting.GRAY)
                append(" $shardDisplayName")
                append(": ")
                append("$amountInHuntingBox") {
                    if (amountUntilMax == 0) withColor(ChatFormatting.GREEN)
                    else if (amountInHuntingBox > 0) withColor(color)
                    else withColor(ChatFormatting.RED)
                }
                if (amountUntilMax > 0) {
                    append("/")
                    append("$amountUntilMax") {
                        withColor(ChatFormatting.GREEN)
                    }
                }
            }
            renderable += Renderable.clickable(
                Renderable.text(text),
                onLeftClick = { toggleShard(shardId) },
                tips = listOf("§cClick to remove from tracker")
            )
        }

        val list = mutableListOf<Renderable>(Renderable.text("§e§lAttribute Shard Tracker"))
        list += renderable
        if (invCurrentlyOpen) {
            list += Renderable.clickable(
                "§e[Import From SkyShards]",
                onLeftClick = ::importFromSkyShards,
                tips = listOf(
                    "Imports shard recipe exported from SkyShards",
                    "This will reset the currently tracked shards",
                    "You can also do §e/shimportskyshards§f to import shards"
                )
            )

            list += Renderable.clickable(
                "§c[Reset Display]",
                onLeftClick = ::clearTrackedShards,
                tips = listOf("This will reset the currently tracked shards and hide the display")
            )
        }
        return list
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiRenderTop(event: GuiRenderEvent.GuiOnTopRenderEvent) {
        if (!isEnabled()) return
        renderables?.let {
            config.position.renderRenderables(it, posLabel = "Shard Tracker")
        }
    }

    private fun isInsideShardsMenu(): Boolean {
        return AttributeShardsData.attributeMenuInventory.isInside() ||
            AttributeShardsData.huntingBoxInventory.isInside() ||
            AttributeShardsData.isInFusionMachine()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiKeyPress(event: GuiKeyPressEvent) {
        if (!isEnabled()) return
        if (!config.selectShardKeybind.isKeyHeld()) return
        if (!isInsideShardsMenu()) return
        val stack = event.stackUnderCursor ?: return
        val internalName = stack.getInternalName()
        if (internalName == NeuInternalName.NONE) return
        toggleShard(internalName)
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onTooltip(event: ToolTipTextEvent) {
        if (!isEnabled()) return
        if (!isInsideShardsMenu()) return
        if (config.selectShardKeybind == InputConstants.UNKNOWN) return
        if (!AttributeShardsData.isAttributeShard(event.itemStack.getInternalName())) return
        event.toolTip.add("§ePress ${config.selectShardKeybind.fullDisplayName} to track this shard.")
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shimportskyshards") {
            description = "Imports SkyShards material export"
            category = CommandCategory.USERS_ACTIVE
            simpleCallback {
                importFromSkyShards()
            }
        }
    }

    private fun clearTrackedShards() {
        trackedShards.clear()
        display.reset()
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun importFromSkyShards() {
        if (!isEnabled()) {
            ChatUtils.chatAndOpenConfig(
                "§cAttribute Shard Tracker is disabled. §eClick here to enable it",
                SkyHanniMod.feature.hunting.shardTracker::enabled,
            )
        }
        SkyHanniMod.launchCoroutine("reading SkyShards data from clipboard") {
            val clipboard = OSUtils.readFromClipboard()
            if (clipboard == null) {
                ChatUtils.chat("Import from SkyShards failed, make sure you have a valid recipe copied.")
                return@launchCoroutine
            }
            val split = clipboard.split(":")
            val prefix = split.first()
            val suffix = split.getOrNull(1)
            if (!(prefix.startsWith("<NoFrillsRecipe>(V") || prefix.startsWith("<SkyHanniRecipe>(V")) || suffix == null) {
                ChatUtils.chat("Import from SkyShards failed, make sure you have a valid recipe copied.")
                return@launchCoroutine
            }
            val base = Base64.decode(suffix.trim())
            val data = GZIPInputStream(base.inputStream()).use { it.readBytes() }.decodeToString()
            val skyShardsData: List<SkyShardsExportData> = ConfigManager.gson.fromJson(data, SkyShardsExportJson.TYPE)
            clearTrackedShards()
            for (shardData in skyShardsData) {
                if (shardData.source != "Direct" && shardData.source != null) continue
                val shardName = ItemResolutionQuery.attributeNameToInternalName(shardData.name) ?: continue
                trackedShards[shardName] = shardData.needed
            }
            display.reset()
        }
    }
}
