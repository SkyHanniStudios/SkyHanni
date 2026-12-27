package at.hannibal2.skyhanni.test.command.record

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierUtils
import at.hannibal2.skyhanni.config.commands.brigadier.LiteralCommandBuilder
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.ParticleUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier

@SkyHanniModule
object RecordParticlesCommand : RecordWorldCommand<ParticleEvent, Identifier>(commonName = "particle") {
    override val config get() = DevApi.config.debug.recordParticles

    override val registerIgnoreBlock: LiteralCommandBuilder.() -> Unit = {
        argCallback("name", BrigadierArguments.string(), BrigadierUtils.dynamicSuggestionProvider { allParticleIds }) {
            val type = ParticleUtils.getParticleTypeByName(it) ?: return@argCallback
            handleIgnorable(type)
        }
    }

    override fun ParticleEvent.getTypeIdentifier(): Identifier = BuiltInRegistries.PARTICLE_TYPE.getKey(type)
        ?: throw IllegalStateException("Particle type $type is not registered in the registry")

    override fun ParticleEvent.formatForDisplay() =
        Renderable.text("§3${getTypeIdentifier()} §8c:$count §7xs:$xSpeed ys:$ySpeed zs:$zSpeed")

    override fun ParticleEvent.formatForWorldRender() =
        "§7C: §e$count §7XS: §a${xSpeed.roundTo(2)} §7YS: §a${ySpeed.roundTo(2)} §7ZS: §a${zSpeed.roundTo(2)}"

    // No explicit filtering for particles, all particles are recorded in this context.
    override fun ParticleEvent.shouldAcceptRecordableEvent(): Boolean = true

    private val allParticleIds: List<String> by lazy {
        BuiltInRegistries.PARTICLE_TYPE.keySet().map { it.toString() }.sorted()
    }

    @HandleEvent(priority = HandleEvent.LOWEST, receiveCancelled = true)
    private fun onParticle(event: ParticleEvent) = onRecordableEvent(event)

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(94, "dev.debug.trackParticlePosition", "dev.debug.trackParticle.position")
        event.move(152, "dev.debug.trackParticle", "dev.debug.recordParticles")
    }
}
