package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.data.MinecraftData
import at.hannibal2.skyhanni.data.entity.EntityGroup
import at.hannibal2.skyhanni.data.entity.EntityGroupDetection
import at.hannibal2.skyhanni.data.entity.EntityGroupKind
import at.hannibal2.skyhanni.data.menu.MenuReader
import at.hannibal2.skyhanni.data.menu.RecordedHeadItem
import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.ItemClickEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.entity.EntityGroupEvent
import at.hannibal2.skyhanni.events.menu.MenuOpenedEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.features.combat.Deployable
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.test.command.record.RecordParticlesCommand
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.ColorUtils
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHelmetSkin
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.animated.AnimatedItemStackRenderable.Companion.animatedItemStack
import at.hannibal2.skyhanni.utils.renderables.animated.framed.AnimatedFrameLocalStorage
import at.hannibal2.skyhanni.utils.renderables.animated.framed.FrameTickRateProvider
import at.hannibal2.skyhanni.utils.renderables.animated.framed.ItemStackAnimatedFrame
import at.hannibal2.skyhanni.utils.renderables.animated.rotate.AnimatedRotationLocalStorage
import at.hannibal2.skyhanni.utils.renderables.interactables.RotatableDragRenderable.Companion.rotatableDrag
import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Records subjects: one frame tracker per part, fed by equipment packets, with entity groups as the entity source.
 */
@SkyHanniModule
object SubjectRecorder {

    private class LiveSubject(
        val type: String,
        val group: String,
        val id: String,
        var variant: String,
        val distinctFrames: Boolean,
    ) {
        val parts = CopyOnWriteArrayList<FrameTracker>()
        val particles = ParticleTally()

        fun part(index: Int): FrameTracker {
            while (parts.size <= index) parts += FrameTracker(distinctFrames, if (distinctFrames) parts.firstOrNull() else null)
            return parts[index]
        }

        fun isItem(type: String, group: String, id: String): Boolean = this.type == type && this.group == group && this.id == id

        fun toSubject(): RecordSubject {
            val recorded = if (distinctFrames) parts.take(1) else parts
            return RecordSubject(type, group, id, variant, recorded.map { it.toPart() }, particles.export())
        }

        private fun FrameTracker.toPart(): RecordedPart {
            val still = staticFrame ?: return RecordedPart(frames.map { RecordedFrame(it.fullTexture, it.serverTicks) }, loopCount, sure)
            val settled = if (staticMillis >= FrameTracker.SOFT_MILLIS) 1.0 else 0.0
            return RecordedPart(listOf(RecordedFrame(still.fullTexture, ticks = 0)), loops = 0, sure = settled)
        }
    }

    private class Armed(val item: RecordedItem, val classification: Classification, val kind: EntityGroupKind) {
        val firstVariant: String
            get() = when {
                classification.selectable -> "${VARIANT_PLACEHOLDER}1"
                else -> classification.axis?.let { it.detected ?: "${STATE_PLACEHOLDER}1" } ?: RecordSubject.NO_VARIANT
            }

        fun subject(variant: String): LiveSubject? = item.internalName?.let {
            liveSubject(classification.type.name, classification.group, it, variant, classification.distinctFrames)
        }
    }

    private class Preview(val group: EntityGroup, val armed: Armed, var subject: LiveSubject) {
        var variantNames = armed.classification.axis?.variants?.takeIf { it.size == 2 && subject.variant in it }.orEmpty()
        var lastSwitchTick = 0
    }

    private class Manual(val entityId: Int, val subject: LiveSubject, val ownHead: Boolean)

    private class CachedPreview {
        val rotation = AnimatedRotationLocalStorage()
        var frames: List<RecordedFrame> = emptyList()
        var renderable: Renderable? = null
    }

    class Recording(val item: RecordedItem, val classification: Classification, val subject: RecordSubject)

    private const val HELMET_MENU_SLOT = 5
    private const val RIGHT_CLICK_REPEAT_TICKS = 4
    private const val PARTICLE_RANGE = 3.0
    private const val VARIANT_PLACEHOLDER = "VARIANT_"
    private const val STATE_PLACEHOLDER = "STATE_"
    private const val COLOR_FORMAT = "#%06X"
    private const val RGB_MASK = 0xFFFFFF

    private val config get() = DevApi.config.devTool.recorder
    private val slotTrackers = ConcurrentHashMap<Pair<Int, EquipmentSlot>, FrameTracker>()
    private val live = mutableListOf<LiveSubject>()
    private val worldBindings = mutableMapOf<Int, LiveSubject>()
    private val armedItems = mutableMapOf<String, Armed>()
    private val previews = mutableMapOf<String, CachedPreview>()
    private val particleListener: (ParticleEvent) -> Unit = ::onParticle

    @Volatile
    private var manual: Manual? = null

    private var armed: Armed? = null
    private var activePreview: Preview? = null
    private var recordPets = false

    init {
        EntityGroupDetection.enableWhile { RecorderSessions.isEnabled }
        RecorderSessions.onStart(::clear)
    }

    val recording: Recording?
        get() = activePreview?.let { Recording(it.armed.item, it.armed.classification, it.subject.toSubject()) }

    fun idleSubjects(): List<RecordSubject> {
        val recorded = activePreview?.subject
        return live.filter { it !== recorded }.map { it.toSubject() }.filter { it.frameCount > 0 }
    }

    fun nameOf(subject: RecordSubject): String = armedItems[subject.id]?.item?.cleanName ?: subject.id

    val sessionSubjectCount: Int get() = allSessionSubjects().size

    fun sessionSubjects(type: String, group: String, id: String): List<RecordSubject> = best(live.filter { it.isItem(type, group, id) })

    fun recordHead(): Boolean = startManual(MinecraftCompat.localPlayerOrNull, ownHead = true)

    fun recordPlayer(name: String): Boolean =
        startManual(EntityUtils.getPlayerEntities().firstOrNull { it.name.string.equals(name, ignoreCase = true) }, ownHead = false)

    fun recordPets(): Int {
        recordPets = true
        return EntityGroupDetection.currentGroups
            .filter { it.kind == EntityGroupKind.PET && it.id !in worldBindings }
            .onEach(::startWorld)
            .size
    }

    fun stop(): Int {
        recordPets = false
        endManual()
        endPreview()
        worldBindings.values.toList().forEach(::finish)
        worldBindings.clear()
        armed = null
        return allSessionSubjects().also { if (it.isNotEmpty()) ClipboardUtils.copyToClipboardAsync(exportJson(it)) }.size
    }

    fun clearStored(): Int {
        val subjects = SkyHanniMod.recorderStorage.subjects
        return subjects.size.also {
            subjects.clear()
            RecorderSessions.save()
        }
    }

    fun preview(subject: RecordSubject): Renderable? {
        val frames = subject.parts.firstOrNull { it.frames.isNotEmpty() }?.frames ?: return null
        val cached = previews.getOrPut(subject.key, ::CachedPreview)
        if (cached.frames == frames) return cached.renderable
        val animated = Renderable.animatedItemStack {
            frameStorage = AnimatedFrameLocalStorage(
                frames.map { ItemStackAnimatedFrame(it.toItemStack(), it.ticks.coerceAtLeast(1)) },
                FrameTickRateProvider.ofFrame(),
            )
            rotationStorage = cached.rotation
            scale = NeuItems.ITEM_FONT_SIZE * config.previewScale
        }
        cached.frames = frames
        return Renderable.rotatableDrag(animated, cached.rotation).also { cached.renderable = it }
    }

    private fun clear() {
        slotTrackers.clear()
        live.clear()
        worldBindings.clear()
        previews.clear()
        armed = null
        manual = null
        activePreview = null
        recordPets = false
        RecordParticlesCommand.removeListener(particleListener)
    }

    private fun isPlaceholder(variant: String) = variant.startsWith(VARIANT_PLACEHOLDER) || variant.startsWith(STATE_PLACEHOLDER)

    private fun best(subjects: List<LiveSubject>): List<RecordSubject> =
        subjects.map { it.toSubject() }.groupBy { it.key }.values.map { it.max() }

    private fun allSessionSubjects(): List<RecordSubject> = best(live).filter { it.frameCount > 0 }

    private fun liveSubject(
        type: String,
        group: String,
        id: String,
        variant: String = RecordSubject.NO_VARIANT,
        distinctFrames: Boolean = false,
    ): LiveSubject {
        val existing = if (isPlaceholder(variant)) null else live.firstOrNull { it.isItem(type, group, id) && it.variant == variant }
        return existing ?: LiveSubject(type, group, id, variant, distinctFrames).also { live += it }
    }

    private fun entityKind(group: String): EntityGroupKind? = when (group) {
        SkinRecordType.PET_SKIN -> EntityGroupKind.PET
        SkinRecordType.HELMET_SKIN, DyeRecordType.name -> EntityGroupKind.PREVIEW_NPC
        SkinRecordType.DEPLOYABLE_SKIN -> EntityGroupKind.DEPLOYABLE
        else -> null
    }

    private fun arm(item: RecordedItem, classification: Classification): Boolean {
        val id = item.internalName ?: return false
        val kind = entityKind(classification.group) ?: return false
        val next = Armed(item, classification, kind)
        armedItems[id] = next
        armed = next
        activePreview?.takeIf { it.armed.item.internalName == id }?.let { startPreview(it.group, next) }
        return true
    }

    private fun String.textureHash(): String =
        runCatching { StringUtils.decodeBase64(this).substringAfter("/texture/").substringBefore('"') }.getOrDefault(this)

    private fun SafeItemStack.toFrame(): FrameTracker.FrameRecord? {
        RecordedHeadItem.from(this)?.let {
            return FrameTracker.FrameRecord(it.owner, it.texture, it.signature, clientTicks = 0, serverTicks = 0, it.texture.textureHash())
        }
        val color = get(DataComponents.DYED_COLOR)?.rgb ?: return null
        return FrameTracker.FrameRecord(texture = COLOR_FORMAT.format(Locale.ROOT, color and RGB_MASK), clientTicks = 0, serverTicks = 0)
    }

    private fun RecordedFrame.toItemStack(): SafeItemStack {
        if (texture.startsWith("#")) {
            val color = DyedItemColor(ColorUtils.getColorFromHex(texture) and RGB_MASK)
            return SafeItemStack(Items.LEATHER_HELMET).apply { set(DataComponents.DYED_COLOR, color) }
        }
        val owner = runCatching { UUID.fromString(texture.substringBefore(':', "")) }.getOrNull() ?: UUID.randomUUID()
        return ItemUtils.createSkull("Recorded frame", owner.toString(), texture.substringAfter(':'))
    }

    private fun bind(entity: LivingEntity, slot: EquipmentSlot, tracker: FrameTracker) {
        synchronized(slotTrackers) {
            tracker.record(MinecraftData.totalServerTicks, ClientEvents.totalTicks, entity.getItemBySlot(slot).toFrame())
            slotTrackers[entity.id to slot] = tracker
        }
        RecorderPanel.markDirty()
    }

    private fun bindGroup(group: EntityGroup, subject: LiveSubject) {
        if (!subject.distinctFrames) {
            group.getParts().forEachIndexed { index, entity -> bind(entity, group.slot, subject.part(index)) }
            return
        }
        listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
            .forEachIndexed { index, slot -> bind(group.lead, slot, subject.part(index)) }
    }

    private fun finish(subject: LiveSubject, whole: Boolean = false) {
        synchronized(slotTrackers) {
            slotTrackers.values.removeAll(subject.parts.toSet())
            for (tracker in subject.parts) {
                if (whole) tracker.record(MinecraftData.totalServerTicks, ClientEvents.totalTicks, null)
                else tracker.cut(MinecraftData.totalServerTicks, ClientEvents.totalTicks)
            }
        }
        store(subject.toSubject())
        RecorderPanel.markDirty()
    }

    private fun store(subject: RecordSubject) {
        if (isPlaceholder(subject.variant) || subject.frameCount == 0) return
        val subjects = SkyHanniMod.recorderStorage.subjects
        if (subjects[subject.key]?.let { it > subject } == true) return
        subjects[subject.key] = subject
        RecorderSessions.save()
    }

    private fun startPreview(group: EntityGroup, next: Armed) {
        val subject = next.subject(next.firstVariant) ?: return
        endPreview()
        activePreview = Preview(group, next, subject)
        bindGroup(group, subject)
        if (next.classification.particles) RecordParticlesCommand.addListener(particleListener)
        ChatUtils.chat("Recording §e${next.item.cleanName}§e from its preview.")
    }

    private fun endPreview() {
        activePreview?.let { finish(it.subject) }
        activePreview = null
        RecordParticlesCommand.removeListener(particleListener)
    }

    private fun onParticle(event: ParticleEvent) {
        val preview = activePreview ?: return
        val origin = preview.group.lead.getLorenzVec()
        if (event.location.distance(origin) <= PARTICLE_RANGE) preview.subject.particles.add(event, origin, ClientEvents.totalTicks)
    }

    private fun startWorld(group: EntityGroup) {
        val subject = worldSubject(group) ?: return
        worldBindings[group.id] = subject
        bindGroup(group, subject)
    }

    private val EntityGroup.deployed get() = kind == EntityGroupKind.DEPLOYABLE && getNameStand() != null

    private fun EntityGroup.label(): String? = getNameStand()?.customName?.string?.removeColor()

    private fun EntityGroup.isPreviewOf(item: RecordedItem): Boolean =
        kind != EntityGroupKind.PET || label()?.contains(item.cleanName) == true

    private fun SafeItemStack.skinId(): String? = getHelmetSkin()?.asString()

    private fun worldSubject(group: EntityGroup): LiveSubject? {
        val label = group.label()
        val skinId = group.lead.getItemBySlot(group.slot).skinId()
        return when {
            group.kind == EntityGroupKind.PET -> label?.let { liveSubject(SkinRecordType.name, SkinRecordType.PET_SKIN, it) }
            skinId != null -> {
                val variant = armedItems[skinId]?.classification?.axis?.current ?: RecordSubject.NO_VARIANT
                liveSubject(SkinRecordType.name, SkinRecordType.DEPLOYABLE_SKIN, skinId, variant)
            }

            else -> Deployable.entries.firstOrNull { it.pattern.matches(label) }?.let {
                liveSubject(EntityGroupKind.DEPLOYABLE.name, it.type.name, it.name)
            }
        }
    }

    private fun startManual(entity: LivingEntity?, ownHead: Boolean): Boolean {
        entity ?: return false
        endManual()
        val head = entity.getItemBySlot(EquipmentSlot.HEAD)
        val id = head.skinId() ?: head.getInternalNameOrNull()?.asString() ?: entity.name.string
        val subject = liveSubject(SkinRecordType.name, SkinRecordType.HELMET_SKIN, id)
        manual = Manual(entity.id, subject, ownHead)
        bind(entity, EquipmentSlot.HEAD, subject.part(0))
        return true
    }

    private fun endManual() {
        manual?.let { finish(it.subject) }
        manual = null
    }

    private fun nextVariant(preview: Preview): String {
        val current = preview.subject.variant
        val names = preview.variantNames
        if (current in names) return names[(names.indexOf(current) + 1) % names.size]
        val prefix = if (preview.armed.classification.selectable) VARIANT_PLACEHOLDER else STATE_PLACEHOLDER
        val count = preview.armed.classification.variantCount.coerceAtLeast(2)
        val index = current.removePrefix(prefix).toIntOrNull() ?: 0
        return "$prefix${index % count + 1}"
    }

    private fun switchVariant(name: String?) {
        val preview = activePreview ?: return
        if (ClientEvents.totalTicks - preview.lastSwitchTick <= RIGHT_CLICK_REPEAT_TICKS) return
        preview.lastSwitchTick = ClientEvents.totalTicks
        val variant = name ?: nextVariant(preview)
        if (variant == preview.subject.variant) return
        val subject = preview.armed.subject(variant) ?: return
        finish(preview.subject)
        preview.subject = subject
        bindGroup(preview.group, subject)
        ChatUtils.chat("Recording variant §e$variant§e.")
    }

    private fun nameSelected(preview: Preview, name: String) {
        val current = preview.subject
        if (current.variant == name || !isPlaceholder(current.variant)) return
        val other = live.firstOrNull { it !== current && it.isItem(current.type, current.group, current.id) && it.variant == name }
        if (other == null) {
            current.variant = name
            return
        }
        finish(current)
        live -= current
        preview.subject = other
        bindGroup(preview.group, other)
    }

    private fun RecordSubject.exportName(part: Int): String {
        val base = if (variant == RecordSubject.NO_VARIANT) id else "${id}_${variant.uppercase().replace(" ", "_")}"
        return if (part == 0) base else "${base}_PART_${part + 1}"
    }

    private fun RecordedPart.export(): Map<String, Any> =
        mapOf("textures" to frames.map { it.texture }, "ticksPerTexture" to frames.map { it.ticks }, "ticks" to 0)

    private fun exportJson(subjects: List<RecordSubject>): String = ConfigManager.gson.toJson(
        subjects.flatMap { subject ->
            subject.parts.withIndex()
                .filter { it.value.frames.isNotEmpty() }
                .map { (index, part) -> subject.exportName(index) to part.export() }
        }.toMap(),
    )

    private fun onItem(entityId: Int, slot: EquipmentSlot, item: SafeItemStack) {
        val changed = synchronized(slotTrackers) {
            slotTrackers[entityId to slot]?.record(MinecraftData.totalServerTicks + 1, ClientEvents.totalTicks, item.toFrame())
        }
        if (changed == true) RecorderPanel.markDirty()
    }

    private fun onOwnHelmet(item: SafeItemStack) {
        manual?.takeIf { it.ownHead }?.let { onItem(it.entityId, EquipmentSlot.HEAD, item) }
    }

    @HandleEvent
    private fun onPacketReceived(event: PacketReceivedEvent) {
        if (slotTrackers.isEmpty()) return
        when (val packet = event.packet) {
            is ClientboundSetEquipmentPacket -> for (slot in packet.slots) onItem(packet.entity, slot.first, slot.second)
            is ClientboundContainerSetSlotPacket -> if (packet.containerId == 0 && packet.slot == HELMET_MENU_SLOT) {
                onOwnHelmet(packet.item)
            }

            is ClientboundContainerSetContentPacket -> if (packet.containerId == 0) {
                packet.items.getOrNull(HELMET_MENU_SLOT)?.let(::onOwnHelmet)
            }
        }
    }

    @HandleEvent
    private fun onWorldChange() {
        endManual()
        armed = null
    }

    @HandleEvent
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!RecorderSessions.isEnabled) return
        val item = MenuReader.current?.items?.get(event.slotId)?.recorded ?: return
        if (SkinRecordType.isVariantEntry(item)) {
            if (!SkinRecordType.isSelectedEntry(item)) switchVariant(item.cleanName)
            return
        }
        if (!SkinRecordType.isPreviewClick(item, event.mouseType)) return
        val classification = RecordTypes.classify(item) ?: return
        if (arm(item, classification)) ChatUtils.chat("Recorder armed for §e${item.cleanName}§e.")
    }

    @HandleEvent
    private fun onItemClick(event: ItemClickEvent) {
        val preview = activePreview ?: return
        if (event.itemInHand?.getInternalNameOrNull() != "SWAPPABLE_PREVIEW".toInternalName()) return
        val opensMenu = preview.armed.classification.selectable && event.clickType == InteractClickType.LEFT_CLICK
        if (!opensMenu) switchVariant(null)
    }

    @HandleEvent
    private fun onMenuOpened(event: MenuOpenedEvent) {
        val preview = activePreview ?: return
        val entries = event.snapshot.orderedItems.map { it.recorded }.filter(SkinRecordType::isVariantEntry)
        if (entries.isEmpty()) return
        preview.variantNames = entries.map { it.cleanName }
        entries.firstOrNull(SkinRecordType::isSelectedEntry)?.let { nameSelected(preview, it.cleanName) }
    }

    @HandleEvent
    private fun onEntityGroupSpawn(event: EntityGroupEvent.Spawn) {
        if (!RecorderSessions.isEnabled) return
        val group = event.group
        val waiting = armed?.takeIf { it.kind == group.kind && !group.deployed && group.isPreviewOf(it.item) }
        if (waiting != null) {
            startPreview(group, waiting)
            armed = null
            return
        }
        if (group.deployed && config.recordWorld || group.kind == EntityGroupKind.PET && recordPets) startWorld(group)
    }

    private fun discard(preview: Preview) {
        slotTrackers.values.removeAll(preview.subject.parts.toSet())
        live -= preview.subject
        activePreview = null
        armed = preview.armed
        RecordParticlesCommand.removeListener(particleListener)
    }

    @HandleEvent
    private fun onEntityGroupUpdate(event: EntityGroupEvent.Update) {
        val group = event.group
        val preview = activePreview?.takeIf { it.group === group }
        if (preview != null && !group.deployed) return bindGroup(group, preview.subject)
        preview?.let(::discard)
        val bound = worldBindings[group.id]
        when {
            bound != null -> bindGroup(group, bound)
            group.deployed && config.recordWorld -> startWorld(group)
        }
    }

    @HandleEvent
    private fun onEntityGroupDeSpawn(event: EntityGroupEvent.DeSpawn) {
        val group = event.group
        activePreview?.takeIf { it.group === group }?.let {
            finish(it.subject, whole = true)
            activePreview = null
        }
        worldBindings.remove(group.id)?.let { finish(it, whole = true) }
    }
}
