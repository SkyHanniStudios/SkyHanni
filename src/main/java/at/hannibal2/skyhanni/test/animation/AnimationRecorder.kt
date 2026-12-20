package at.hannibal2.skyhanni.test.animation

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.MinecraftData
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.minecraft.ServerTickEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.test.animation.AnimationState.getFrameTexture
import at.hannibal2.skyhanni.test.animation.AnimationState.isPetTextureStand
import at.hannibal2.skyhanni.test.animation.AnimationState.isPreviewNpc
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.cleanName
import at.hannibal2.skyhanni.utils.EntityUtils.getPlayerEntities
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.MobUtils
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.animated.AnimatedItemStackRenderable.Companion.animatedItemStack
import at.hannibal2.skyhanni.utils.renderables.animated.framed.AnimatedFrameLocalStorage
import at.hannibal2.skyhanni.utils.renderables.animated.framed.FrameTickRateProvider
import at.hannibal2.skyhanni.utils.renderables.animated.framed.ItemStackAnimatedFrame
import at.hannibal2.skyhanni.utils.renderables.animated.rotate.AnimatedRotationLocalStorage
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.interactables.RotatableDragRenderable.Companion.rotatableDrag
import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import net.minecraft.client.Minecraft
import net.minecraft.client.player.RemotePlayer
import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@SkyHanniModule
object AnimationRecorder {

    private const val HELMET_MENU_SLOT = 5

    private val config get() = DevApi.config.devTool.recordAnimations
    private val debugRenderables = mutableMapOf<String, Renderable>()
    private val rotationStorages = mutableMapOf<String, AnimatedRotationLocalStorage>()

    private data class RebuildRequest(
        val displayName: String,
        val mode: AnimationState.RecordingMode,
        val tracker: AnimationFrameTracker,
    )

    private val pendingRebuilds = ConcurrentHashMap<String, RebuildRequest>()

    // Entity IDs of armor stands that existed at the time of the last preview click.
    // These are pre-existing world pets and must not be recorded under the skin name.
    // Only newly appeared stands (the actual preview) should be tracked.
    private val preExistingStandIds = mutableSetOf<Int>()

    private val packetEquipment = ConcurrentHashMap<Int, ConcurrentHashMap<EquipmentSlot, Pair<SafeItemStack, SimpleTimeMark>>>()
    private val removedEntityIds = ConcurrentHashMap.newKeySet<Int>()

    private val slotTrackers = ConcurrentHashMap<Pair<Int, EquipmentSlot>, AnimationFrameTracker>()
    private val dirtyTrackers = ConcurrentHashMap.newKeySet<AnimationFrameTracker>()

    @Volatile
    private var ignoredStands: String? = null

    @Volatile
    private var ownHelmetSource: String? = null

    fun clearDebugRenderables() {
        ignoredStands = null
        ownHelmetSource = null
        slotTrackers.clear()
        dirtyTrackers.clear()
        pendingRebuilds.clear()
        debugRenderables.clear()
        rotationStorages.clear()
        preExistingStandIds.clear()
        packetEquipment.clear()
        removedEntityIds.clear()
    }

    @HandleEvent
    private fun onPacket(event: PacketReceivedEvent) {
        if (!AnimationState.isRecording) return
        when (val packet = event.packet) {
            is ClientboundSetEquipmentPacket -> for (slot in packet.slots) {
                val isOwnHelmet = slot.first == EquipmentSlot.HEAD && packet.entity == Minecraft.getInstance().player?.id
                if (isOwnHelmet) ownHelmetSource = "equipment packet"
                recordPacketItem(packet.entity, slot.first, slot.second)
            }

            is ClientboundContainerSetSlotPacket -> if (packet.containerId == 0 && packet.slot == HELMET_MENU_SLOT) {
                recordOwnHelmet(packet.item, "slot packet")
            }

            is ClientboundContainerSetContentPacket -> if (packet.containerId == 0) {
                val helmet = packet.items.getOrNull(HELMET_MENU_SLOT)
                if (helmet != null) recordOwnHelmet(helmet, "content packet")
            }

            is ClientboundRemoveEntitiesPacket -> for (id in packet.entityIds) {
                removedEntityIds += id
                packetEquipment -= id
            }

            is ClientboundAddEntityPacket -> removedEntityIds -= packet.id
        }
    }

    private fun recordOwnHelmet(item: SafeItemStack, source: String) {
        val playerId = Minecraft.getInstance().player?.id ?: return
        ownHelmetSource = source
        recordPacketItem(playerId, EquipmentSlot.HEAD, item)
    }

    private fun recordPacketItem(entityId: Int, slot: EquipmentSlot, item: SafeItemStack) {
        val now = SimpleTimeMark.now()
        packetEquipment.getOrPut(entityId) { ConcurrentHashMap() }[slot] = item to now
        val tracker = slotTrackers[entityId to slot] ?: return
        val nextTick = MinecraftData.totalServerTicks + 1
        if (tracker.recordAndDidChange(nextTick, ClientEvents.totalTicks, item.getFrameTexture(), now)) dirtyTrackers += tracker
    }

    private fun LivingEntity.latestItem(slot: EquipmentSlot): Pair<SafeItemStack, SimpleTimeMark>? =
        if (id in removedEntityIds) null else packetEquipment[id]?.get(slot) ?: (getItemBySlot(slot) to SimpleTimeMark.now())

    private fun AnimationFrameTracker.recordFrom(serverTick: Int, entity: LivingEntity?, slot: EquipmentSlot): Boolean {
        if (entity != null) slotTrackers[entity.id to slot] = this
        val seen = entity?.latestItem(slot)
        val time = seen?.second ?: SimpleTimeMark.now()
        val changed = recordAndDidChange(serverTick, ClientEvents.totalTicks, seen?.first?.getFrameTexture(), time)
        return dirtyTrackers.remove(this) || changed
    }

    @HandleEvent
    private fun onServerTick(event: ServerTickEvent) {
        if (!config.enabled.get()) return
        val currentState = AnimationState.state.takeIf {
            it.mode != AnimationState.RecordingMode.NONE
        } ?: return
        if (Minecraft.getInstance().level == null) return AnimationState.state.reset()
        event.recordTick(currentState)
    }

    private fun ServerTickEvent.recordTick(currentState: AnimationState.RecordingState) {
        when (currentState.mode) {
            AnimationState.RecordingMode.NONE -> return

            AnimationState.RecordingMode.HEAD -> {
                val label = ownHelmetSource?.let { "head §7via $it" } ?: "head"
                if (currentState.tracker.recordFrom(tick, Minecraft.getInstance().player, EquipmentSlot.HEAD)) {
                    rebuildRenderable("head", label, AnimationState.RecordingMode.HEAD, currentState.tracker)
                }
            }

            AnimationState.RecordingMode.PET, AnimationState.RecordingMode.PREVIEW -> {
                val skinName = currentState.skinName ?: return
                val seenKeys = mutableSetOf<String>()
                var preExisting = 0
                var unlabeled = 0
                EntityUtils.getEntitiesNearby<ArmorStand>(32.0) {
                    it.isPetTextureStand()
                }.forEach { stand ->
                    // Skip stands that existed before the preview click, those are world pets.
                    if (stand.id in preExistingStandIds) {
                        preExisting++
                        return@forEach
                    }
                    val displayName = stand.getPetDisplayName()
                    if (displayName == "Armor Stand") {
                        unlabeled++
                        return@forEach
                    }

                    val recordingKey = "$skinName:$displayName"
                    seenKeys.add(recordingKey)
                    val recording = currentState.petRecordings.getOrPut(recordingKey) {
                        AnimationState.ArmorStandRecording(displayName, skinName)
                    }
                    if (recording.tracker.recordFrom(tick, stand, EquipmentSlot.MAINHAND)) {
                        rebuildRenderable(recordingKey, skinName, currentState.mode, recording.tracker)
                    }
                }
                val npc = Minecraft.getInstance().player?.let { localPlayer ->
                    EntityUtils.getEntitiesNearby<RemotePlayer>(32.0) { it.isPreviewNpc(localPlayer) }.firstOrNull()
                }
                if (npc != null) {
                    seenKeys.add(skinName)
                    val tracker = currentState.petRecordings.getOrPut(skinName) {
                        AnimationState.ArmorStandRecording(skinName, skinName)
                    }.tracker
                    if (tracker.recordFrom(tick, npc, EquipmentSlot.HEAD)) {
                        rebuildRenderable(skinName, skinName, currentState.mode, tracker)
                    }
                }
                // Signal a sequence break for any tracked stand not seen this tick.
                // This prevents a spurious frame transition when the entity reappears after a reset.
                for ((key, recording) in currentState.petRecordings) {
                    if (key in seenKeys) continue
                    if (recording.tracker.recordAndDidChange(tick, ClientEvents.totalTicks, null)) {
                        rebuildRenderable(key, "${recording.outputName} §c(preview ended)", currentState.mode, recording.tracker)
                    }
                }
                ignoredStands = "§7No preview entity. Ignored pet stands: §e$preExisting§7 pre-existing, §e$unlabeled§7 unlabeled"
                    .takeIf { seenKeys.isEmpty() && preExisting + unlabeled > 0 }
            }

            AnimationState.RecordingMode.PLAYER -> {
                val name = currentState.trackedPlayer
                val player = Minecraft.getInstance().player?.takeIf { it.name.string.equals(name, ignoreCase = true) }
                    ?: getPlayerEntities().firstOrNull { it.name.string.equals(name, ignoreCase = true) }
                if (currentState.tracker.recordFrom(tick, player, EquipmentSlot.HEAD)) {
                    rebuildRenderable(name, name, AnimationState.RecordingMode.PLAYER, currentState.tracker)
                }
            }
        }
    }

    @HandleEvent
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!config.enabled.get()) return
        val item = event.item ?: return
        val lastLore = item.getLoreComponent().lastOrNull()?.string ?: return
        if (lastLore == "Right-click to preview!" && !event.mouseType.isRightClick()) return
        if (lastLore != "Right-click to preview!" && lastLore != "Click to preview!") return
        val displayName = item.cleanName
        val internalName = item.getInternalNameOrNull()?.asString()
        if (internalName == "UPCOMING_SALE") return

        val isFire = displayName == "FIRE SALE!"
        val isNoColor = isFire || displayName.equals("UPCOMING SALE", ignoreCase = true)
        val clickedSkinId = if (isFire) internalName else internalName ?: AnimationState.state.skinId

        if (!AnimationState.isRecording) {
            AnimationState.startRecording(AnimationState.RecordingMode.PREVIEW)
            clearDebugRenderables()
            // Snapshot stands that currently exist so they can be excluded from recording.
            // The preview stand appears AFTER this click, so it will not be in this set.
            // On skin switches (already recording) we keep the original exclusion set.
            // The preview stand is still the same entity and must remain eligible for recording.
            preExistingStandIds.clear()
            EntityUtils.getEntitiesNearby<ArmorStand>(32.0) { it.isPetTextureStand() }
                .mapTo(preExistingStandIds) { it.id }
        }

        val skinName = AnimationState.state.apply {
            skinId = clickedSkinId
            skinColor = if (isNoColor) null else displayName
        }.skinName ?: return
        ChatUtils.chat("Skin identified: §e$skinName§a.")
    }

    @HandleEvent
    private fun onIslandLeave() {
        if (!AnimationState.isRecording) return
        ChatUtils.chat("§cRecording stopped: left island.")
        AnimationState.state.reset()
        clearDebugRenderables()
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) =
        AnimationRecorderCommand.handleEvent(event)

    @HandleEvent
    private fun onWorldChange() {
        AnimationState.state.reset()
        clearDebugRenderables()
    }

    @HandleEvent(GuiRenderEvent::class)
    private fun onGuiRender() {
        if (!config.enabled.get() || !config.debugOverlay.get()) return
        drainPendingRebuilds()
        val ignored = ignoredStands
        if (debugRenderables.isEmpty() && ignored == null) return
        val combined = Renderable.vertical(spacing = 4) {
            addAll(debugRenderables.values)
            if (ignored != null) addString(ignored)
        }
        config.debugPosition.renderRenderable(combined, "Record Animations Debug")
    }

    // Enqueues a rebuild request from a non-render thread (e.g. server tick).
    // No GL work is done here; building happens on the render thread in drainPendingRebuilds.
    private fun rebuildRenderable(
        key: String,
        displayName: String,
        mode: AnimationState.RecordingMode,
        tracker: AnimationFrameTracker,
    ) {
        if (!config.debugOverlay.get()) return
        pendingRebuilds[key] = RebuildRequest(displayName, mode, tracker)
    }

    // Must only be called from the render thread.
    private fun drainPendingRebuilds() {
        if (pendingRebuilds.isEmpty()) return
        val snapshot = pendingRebuilds.entries.toList()
        pendingRebuilds.clear()
        for ((key, request) in snapshot) {
            buildRenderable(key, request.displayName, request.mode, request.tracker)
        }
    }

    /**
     * Builds the debug renderable for a single recording key. Must be called on the render thread.
     *
     * @param key Unique key for this recording (display name for pets, player name, or "head").
     * @param displayName Human-readable label shown in the overlay header.
     * @param mode The current [AnimationState.RecordingMode].
     * @param tracker The [AnimationFrameTracker] whose frames drive the animated item and stats.
     */
    private fun buildRenderable(
        key: String,
        displayName: String,
        mode: AnimationState.RecordingMode,
        tracker: AnimationFrameTracker,
    ) {
        val frames = tracker.orderedFrames.ifEmpty { tracker.previewFrames }
        val preview = frames.takeIf { it.isNotEmpty() }?.let {
            val rotStorage = rotationStorages.getOrPut(key) { AnimatedRotationLocalStorage() }
            val animFrames = it.map { record ->
                ItemStackAnimatedFrame(record.toItemStack(), record.serverTicks)
            }
            val animatedItem = Renderable.animatedItemStack {
                frameStorage = AnimatedFrameLocalStorage(animFrames, FrameTickRateProvider.perFrame())
                rotationStorage = rotStorage
                scale = NeuItems.ITEM_FONT_SIZE * config.previewScale.get()
            }
            Renderable.rotatableDrag(animatedItem, rotStorage)
        }
        debugRenderables[key] = Renderable.vertical(spacing = 2) {
            addString("§a$displayName §7(${mode.name})")
            addString(tracker.captureStatsString)
            val detail = tracker.captureDetailString
            if (detail.isNotEmpty()) addString(detail)
            if (preview != null) add(preview)
            addString(
                if (tracker.verificationErrors == 0) "§aNo errors"
                else "§c${tracker.verificationErrors} verification errors",
            )
        }
    }

    /**
     * Snapshots the tracker's observable state, records the frame, then returns true if anything
     * changed that would require a renderable rebuild (new frame learned, loop completed, or a
     * new raw frame added during learning).
     */
    private fun AnimationFrameTracker.recordAndDidChange(
        serverTick: Int,
        clientTick: Int,
        frame: AnimationFrameTracker.FrameRecord?,
        time: SimpleTimeMark = SimpleTimeMark.now(),
    ): Boolean {
        val framesBefore = frames.size
        val loopsBefore = loopCount
        val rawBefore = rawFrameCount
        val activeBefore = isActive
        record(serverTick, clientTick, frame, time)
        return frames.size != framesBefore || loopCount != loopsBefore || rawFrameCount != rawBefore || isActive != activeBefore
    }

    /** Resolves the level-name display name of a pet armor stand by looking for a nearby [Lv N] label stand. */
    private fun ArmorStand.getPetDisplayName(): String = MobUtils.getArmorStandByRangeAll(this, 4.0).filter {
        it.cleanName.startsWith("[Lv")
    }.minByOrNull { it.distanceTo(this) }?.name?.string ?: name.string

    private fun AnimationFrameTracker.FrameRecord.toItemStack(): SafeItemStack {
        val item = SafeItemStack(Items.PLAYER_HEAD)
        val id = uuid?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: UUID.randomUUID()
        val properties = ImmutableMultimap.builder<String, Property>()
            .put("textures", Property("textures", texture, signature))
            .build()
        val profile = GameProfile(id, "SkyHanniAnim", PropertyMap(properties))
        item.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile))
        return item
    }
}
