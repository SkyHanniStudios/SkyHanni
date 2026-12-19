package at.hannibal2.skyhanni.test.animation

import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.EntityUtils.getSkinTexture
import at.hannibal2.skyhanni.utils.EntityUtils.isNpc
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullOwner
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullSignature
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.StringUtils.pluralize
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.filterNotNullValues
import at.hannibal2.skyhanni.utils.compat.getEquipmentSlots
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.player.RemotePlayer
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Items
import java.util.Base64

object AnimationState {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    private data class AnimationOutput(
        val textures: List<String>,
        val ticksPerTexture: List<Int>,
        private val ticks: Int = 0,
    )

    enum class RecordingMode(val perEntity: Boolean = false) {
        NONE,
        HEAD,
        PET(perEntity = true),
        PREVIEW(perEntity = true),
        PLAYER,
    }

    class ArmorStandRecording(
        private val displayName: String,
        val skinName: String? = null,
        val tracker: AnimationFrameTracker = AnimationFrameTracker(),
    ) {
        val outputName: String get() = skinName ?: displayName
    }

    data class RecordingState(
        var mode: RecordingMode = RecordingMode.NONE,
        var trackedPlayer: String = "",
        val tracker: AnimationFrameTracker = AnimationFrameTracker(),
        val petRecordings: LinkedHashMap<String, ArmorStandRecording> = linkedMapOf(),
        var skinId: String? = null,
        var skinColor: String? = null,
    ) : Resettable {
        val skinName: String? get() = skinId?.let { id ->
            skinColor?.let { color ->
                "${id}_${color.replace(" ", "_").uppercase()}"
            } ?: id
        }
    }

    var state: RecordingState = RecordingState()
        private set

    val isRecording get() = state.mode != RecordingMode.NONE

    fun ArmorStand.isPetTextureStand(): Boolean {
        // Pet stands are invisible
        if (!this.isInvisible) return false
        val equipment = getEquipmentSlots().filterNotNullValues()
        // Pets should only have MAINHAND
        if (equipment.keys.size != 1) return false
        // Item should be a player head
        val _ = equipment[EquipmentSlot.MAINHAND]?.takeIf {
            it.item == Items.PLAYER_HEAD && it.getSkullTexture() != null
        } ?: return false
        return true
    }

    fun RemotePlayer.isPreviewNpc(viewer: Player): Boolean {
        if (!isNpc()) return false
        if (getItemBySlot(EquipmentSlot.HEAD).getSkullTexture() == null) return false
        val skinProfileId = getSkinTexture()?.let(::extractProfileId) ?: return false
        return skinProfileId == viewer.uuid.toString().replace("-", "")
    }

    fun SafeItemStack.getFrameTexture(): AnimationFrameTracker.FrameRecord? = getSkullTexture()?.let { texture ->
        AnimationFrameTracker.FrameRecord(
            uuid = getSkullOwner(),
            texture = texture,
            signature = getSkullSignature(),
            clientTicks = 0,
            serverTicks = 0,
            textureKey = extractTextureUrl(texture) ?: texture,
        )
    }

    /**
     * Decodes a base64 skull texture property and extracts the Minecraft texture CDN URL.
     * The URL is stable across different player profiles serving the same visual skin,
     * unlike the full base64 value which embeds a per-profile timestamp and name.
     * Returns null if decoding or parsing fails.
     */
    private fun extractTextureUrl(base64Texture: String): String? = readTexture(base64Texture) {
        it.getAsJsonObject("textures")
            ?.getAsJsonObject("SKIN")
            ?.get("url")?.asString
    }

    private fun extractProfileId(base64Texture: String): String? = readTexture(base64Texture) {
        it.get("profileId")?.asString
    }

    private fun readTexture(base64Texture: String, read: (JsonObject) -> String?): String? = try {
        val decoded = Base64.getDecoder().decode(base64Texture).toString(Charsets.UTF_8)
        read(JsonParser.parseString(decoded).asJsonObject)
    } catch (_: Exception) {
        null
    }

    fun startRecording(mode: RecordingMode, trackedPlayer: String = "") {
        if (isRecording) ChatUtils.chat("Restarting...")
        state = RecordingState(mode, trackedPlayer)
        val label = if (mode == RecordingMode.PLAYER) "§e$trackedPlayer§a's" else "§e${mode.name.lowercase()}§a"
        ChatUtils.chat("Started recording $label animation frames.")

        if (mode == RecordingMode.PET) ChatUtils.chat("§eMake sure no other armor stands are nearby.")
        ChatUtils.chat("Use §e/shskull stop §ato stop.")
    }

    suspend fun stopRecording() {
        val current = state.takeIf { it.mode != RecordingMode.NONE } ?: return ChatUtils.chat("§cNot currently recording.")

        val totalFrames = if (current.mode.perEntity) current.petRecordings.values.sumOf {
            it.tracker.outputFrames.size
        } else current.tracker.outputFrames.size

        if (totalFrames == 0) {
            ChatUtils.chat("§cNo frames were captured.")
            return state.reset()
        }

        val formattedOutput = buildOutput(current)
        val copied = ClipboardUtils.copyToClipboardAsync(formattedOutput).await() ?: false
        if (!copied) return ChatUtils.chat("§cFailed to copy frames to clipboard.")

        if (current.mode.perEntity) {
            val animated = current.petRecordings.values.filter { it.tracker.outputFrames.size > 1 }
            val unverified = animated.count { it.tracker.loopCount == 0 }
            val unverifiedSuffix = if (unverified > 0) " §c($unverified without a verified loop, raw frames)" else ""
            ChatUtils.chat("§a${animated.size} animated entity/entities copied to clipboard.$unverifiedSuffix")
        } else {
            val tracker = current.tracker
            val framePluralized = "frame".pluralize(totalFrames)
            val loopSuffix = if (tracker.loopCount > 0) {
                val loopPluralized = "loop".pluralize(tracker.loopCount)
                " §7(${tracker.loopCount} $loopPluralized verified)"
            } else " §c(no verified loop, raw frames)"
            val errorSuffix = if (tracker.verificationErrors > 0)
                " §c(${tracker.verificationErrors} verification error(s)!)"
            else ""
            ChatUtils.chat("§a$totalFrames $framePluralized copied to clipboard.$loopSuffix$errorSuffix")
        }
        state.reset()
    }

    private fun buildOutput(state: RecordingState): String = when (state.mode) {
        RecordingMode.PET, RecordingMode.PREVIEW -> gson.toJson(
            state.petRecordings.values.filter {
                it.tracker.outputFrames.size > 1
            }.associate { recording ->
                recording.outputName to recording.tracker.outputFrames.toAnimationOutput()
            },
        )
        else -> gson.toJson(state.tracker.outputFrames.toAnimationOutput())
    }

    private val AnimationFrameTracker.outputFrames: List<AnimationFrameTracker.FrameRecord>
        get() = orderedFrames.ifEmpty { previewFrames }

    private fun List<AnimationFrameTracker.FrameRecord>.toAnimationOutput() = AnimationOutput(
        textures = map { it.fullTexture },
        ticksPerTexture = map { it.serverTicks },
    )
}
