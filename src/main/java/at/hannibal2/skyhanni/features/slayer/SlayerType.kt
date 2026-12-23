package at.hannibal2.skyhanni.features.slayer

import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.animal.wolf.Wolf
import net.minecraft.world.entity.monster.Blaze
import net.minecraft.world.entity.monster.Enderman
import net.minecraft.world.entity.monster.spider.Spider
import net.minecraft.world.entity.monster.zombie.Zombie

enum class SlayerType(
    val displayName: String,
    val rngName: String,
    val clazz: Class<*>,
    val miniBossType: SlayerMiniBossType? = null,
    val otherNames: List<String> = emptyList(),
) {
    REVENANT(
        "Revenant Horror",
        "revenant",
        Zombie::class.java,
        SlayerMiniBossType.REVENANT,
        listOf("Atoned Horror"),
    ),
    TARANTULA(
        "Tarantula Broodfather",
        "tarantula",
        Spider::class.java,
        SlayerMiniBossType.TARANTULA,
        listOf("Conjoined Brood"),
    ),
    SVEN(
        "Sven Packmaster",
        "sven",
        Wolf::class.java,
        SlayerMiniBossType.SVEN,
        listOf("Packmaster Soul"),
    ),
    VOID(
        "Voidgloom Seraph",
        "voidgloom",
        Enderman::class.java,
        SlayerMiniBossType.VOIDLING,
    ),
    INFERNO(
        "Inferno Demonlord",
        "inferno",
        Blaze::class.java,
        SlayerMiniBossType.INFERNAL,
    ),
    VAMPIRE(
        "Bloodfiend",
        "vampire",
        Zombie::class.java,
    ), // previously called "Riftstalker Bloodfiend"
    ;

    companion object {
        fun getByName(name: String): SlayerType? = entries.firstOrNull { slayer ->
            name.contains(slayer.displayName) || slayer.otherNames.any { name.contains(it) }
        }

        fun getByClassName(name: String): SlayerType? = entries.firstOrNull {
            it.clazz.simpleName.removePrefix("Entity").equals(name, ignoreCase = true)
        }
    }
}

enum class SlayerMiniBossType(vararg names: String) {
    REVENANT("Revenant Sycophant", "Revenant Champion", "Deformed Revenant", "Atoned Champion", "Atoned Revenant"),
    TARANTULA("Tarantula Vermin", "Tarantula Beast", "Mutant Tarantula", "Primordial Jockey", "Primordial Viscount"),
    SVEN("Pack Enforcer", "Sven Follower", "Sven Alpha", "Follower Soul", "Primal Soul"),
    VOIDLING("Voidling Devotee", "Voidling Radical", "Voidcrazed Maniac"),
    INFERNAL("Flare Demon", "Kindleheart Demon", "Burningsoul Demon"),
    ;

    @RegexTest("Revenant Sycophant", "☠ Primal Soul")
    val pattern by RepoPattern.pattern(
        "slayer.miniboss.${name.lowercase()}",
        "(?:☠ )?${names.joinToString("|")}",
    )

    companion object {
        fun isMiniboss(name: String) = entries.any { it.pattern.matches(name) }
    }
}
