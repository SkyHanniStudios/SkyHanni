package at.skyhanni.sharedvariables

enum class ProjectTarget(
    val projectName: String,
    val minecraftVersion: MinecraftVersion,
    val fabricLoaderVersion: String = "net.fabricmc:fabric-loader:0.20.1",
    val fabricApiVersion: String,
    val fabricLanguageKotlinVersion: String,
    val hypixelModApiVersion: String = "net.hypixel:mod-api:1.0.3",
    // There is no published version for 26.2+, this one just works. I love hypixel
    val hypixelModApiFabricVersion: String = "maven.modrinth:hypixel-mod-api:1.0.3+build.1+mc26.1",
    val modMenuVersion: String,
    val renderChestVersion: String?,
    val reiVersion: String?,
    val modrinthInfo: ModrinthInfo,
) {
    MODERN_26200(
        "26.2",
        MinecraftVersion.MC26200,
        fabricApiVersion = "net.fabricmc.fabric-api:fabric-api:0.161.0+26.2",
        fabricLanguageKotlinVersion = "net.fabricmc:fabric-language-kotlin:1.14.4+kotlin.2.5.0",
        modMenuVersion = "20.0.4",
        renderChestVersion = "1.0.3+26.2",
        reiVersion = "26.2.820",
        modrinthInfo = ModrinthInfo.FABRIC_26_2,
    ),
    MODERN_26300(
        "26.3",
        MinecraftVersion.MC26300,
        fabricApiVersion = "net.fabricmc.fabric-api:fabric-api:0.168.0+26.3",
        fabricLanguageKotlinVersion = "net.fabricmc:fabric-language-kotlin:1.14.4+kotlin.2.5.0",
        modMenuVersion = "21.0.1",
        renderChestVersion = "2.0.0+26.3",
        reiVersion = "26.3.824",
        modrinthInfo = ModrinthInfo.FABRIC_26_3,
    ),
    MODERN_26400(
        "26.4",
        MinecraftVersion.MC26400,
        fabricApiVersion = "net.fabricmc.fabric-api:fabric-api:0.169.2+26.4",
        fabricLanguageKotlinVersion = "net.fabricmc:fabric-language-kotlin:1.14.4+kotlin.2.5.0",
        modMenuVersion = "22.0.0-rc.1",
        renderChestVersion = "3.0.0-beta.1+26.4",
        reiVersion = null,
        modrinthInfo = ModrinthInfo.FABRIC_26_4,
    )
    ;

    val projectPath get() = ":$projectName"

    companion object {
        fun findByMcVersion(mcVersion: String): ProjectTarget? {
            return entries.find { it.minecraftVersion.versionName == mcVersion }
        }
    }
}
