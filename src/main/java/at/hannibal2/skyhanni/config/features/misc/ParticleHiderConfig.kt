package at.hannibal2.skyhanni.config.features.misc

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag

class ParticleHiderConfig {
    @Expose
    @ConfigOption(name = "Block Break Particle", desc = "")
    @SearchTag("breaking")
    @Accordion
    val blockBreakParticle: BlockBreakParticleConfig = BlockBreakParticleConfig()

    @JvmField
    @Expose
    @ConfigOption(name = "Blaze Particles", desc = "Hide Blaze particles.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideBlazeParticles: Boolean = false

    @JvmField
    @Expose
    @ConfigOption(name = "Enderman Particles", desc = "Hide Enderman particles.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideEndermanParticles: Boolean = false

    @JvmField
    @Expose
    @ConfigOption(name = "Fireball Particles", desc = "Hide fireball particles.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideFireballParticles: Boolean = false

    @JvmField
    @Expose
    @ConfigOption(name = "Fire Particles", desc = "Hide particles from the fire block.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideFireBlockParticles: Boolean = false

    @Expose
    @ConfigOption(name = "Smoke Particles", desc = "Hide smoke particles.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideSmokeParticles: Boolean = false

    @Expose
    @ConfigOption(name = "Far Particles", desc = "Hide particles that are more than a certain number of blocks away.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideFarParticles: Boolean = false

    @Expose
    @ConfigOption(
        name = "Close Redstone Particles",
        desc = "Hide Redstone particles around the player (appear for some potion effects).",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var hideCloseRedstoneParticles: Boolean = false

    @Expose
    @ConfigOption(
        name = "Custom Dye Particles",
        desc = "Hides nearby obtrusive particles from certain armor dyes; " +
            "other players will still see them.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var hideDyeParticles: Boolean = false

    @Expose
    @ConfigOption(
        name = "Nearby Particle Distance",
        desc = "How close (in blocks) a particle should be to be hidden with the above options.",
    )
    @ConfigEditorSlider(minValue = 1f, maxValue = 100f, minStep = 1f)
    var nearbyParticleDistance = 5

    @Expose
    @ConfigOption(
        name = "Far Particle Distance",
        desc = "How far (in blocks) a particle should be to be hidden with the above options.",
    )
    @ConfigEditorSlider(minValue = 1f, maxValue = 100f, minStep = 1f)
    var farParticleDistance = 40
}
