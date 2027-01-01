package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.features.skillprogress.SkillType
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

class SkillExpGainEvent(
    val skill: SkillType,
    val gained: Double,
    val totalXp: Double?,
    val previousTotalXp: Double? = null,
    val source: String = "actionbar",
) : SkyHanniEvent()

/** Fired after the total experience of a skill was read from the action bar or the skill menu. */
@PrimaryFunction("onSkillExperienceUpdate")
object SkillExperienceUpdateEvent : SkyHanniEvent()
