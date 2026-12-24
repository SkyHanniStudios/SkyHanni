package at.hannibal2.skyhanni.data.jsonobjects.repo

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.SkyHanniSoundInstance
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.resources.Identifier
import java.util.regex.PatternSyntaxException
import kotlin.math.abs
import kotlin.time.Duration

/**
 * Time:
 * - All durations are in milliseconds.
 *
 * With cast_time > 0:
 * - Cooldown starts immediately.
 * - Uptime starts after casting finishes.
 * - An activation.cooldown trigger cancels the active cast
 *   and starts the fixed penalty cooldown.
 *
 * Without cast_time:
 * - activation.cooldown overrides the base cooldown.
 */
@KSerializable
data class ItemAbilityJson(
    @Expose @SerializedName("internal_names") val internalNames: List<NeuInternalName>? = null,
    @Expose val cooldown: Duration = Duration.ZERO,
    @Expose @SerializedName("cast_time") val castTime: Duration? = null,
    @Expose val uptime: Duration? = null,
    @Expose @SerializedName("uptime_color") val uptimeColor: LorenzColor? = null,
    @Expose @SerializedName("alternative_position") val alternativePosition: Boolean = false,
    @Expose val triggers: List<ItemAbilityTriggerJson> = emptyList(),
)

@KSerializable
data class ItemAbilityTriggerJson(
    @Expose val type: ItemAbilityTriggerType,
    @Expose val text: String? = null,
    @Expose val match: ItemAbilityMatchType = ItemAbilityMatchType.STARTS_WITH,
    @Expose @SerializedName("sound") private val soundId: Identifier? = null,
    @Expose private val pitch: Float? = null,
    @Expose private val volume: Float? = null,
    @Expose @SerializedName("pitch_tolerance") private val pitchTolerance: Float = 0f,
    @Expose @SerializedName("requires_click") val requiresClick: Boolean = type == ItemAbilityTriggerType.SOUND,
    @Expose val activation: ItemAbilityActivationJson? = null,
) {
    val sound = if (type == ItemAbilityTriggerType.SOUND && soundId != null) {
        ItemAbilitySound(soundId, pitch, volume, pitchTolerance)
    } else null

    private val regex = if (match == ItemAbilityMatchType.REGEX) {
        try {
            text?.toRegex()
        } catch (e: PatternSyntaxException) {
            SkyHanniMod.logger.warn("Disabled invalid ItemAbilities $type regex '$text': ${e.description}")
            null
        }
    } else null

    fun matches(type: ItemAbilityTriggerType, cleanMessage: String): Boolean {
        if (this.type != type || text == null) return false
        return when (match) {
            ItemAbilityMatchType.STARTS_WITH -> cleanMessage.startsWith(text)
            ItemAbilityMatchType.CONTAINS -> text in cleanMessage
            ItemAbilityMatchType.REGEX -> regex?.matches(cleanMessage) == true
        }
    }
}

data class ItemAbilitySound(
    val id: Identifier,
    private val expectedPitch: Float?,
    private val expectedVolume: Float?,
    private val pitchTolerance: Float,
) : SoundInstance by SkyHanniSoundInstance(id, expectedPitch ?: 1f, expectedVolume ?: 1f, isWarning = false) {
    private val eventName = id.toString().removePrefix("minecraft:")

    fun matches(event: PlaySoundEvent): Boolean =
        event.soundName == eventName &&
            (expectedVolume == null || event.volume == expectedVolume) &&
            (expectedPitch == null || abs(event.pitch - expectedPitch) <= pitchTolerance)
}

enum class ItemAbilityTriggerType {
    SOUND,
    CHAT,
    ACTION_BAR,
}

enum class ItemAbilityMatchType {
    STARTS_WITH,
    CONTAINS,
    REGEX,
}

@KSerializable
data class ItemAbilityActivationJson(
    @Expose val uptime: Duration? = null,
    @Expose val color: LorenzColor? = null,
    @Expose val cooldown: Duration? = null,
)
