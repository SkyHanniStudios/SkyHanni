import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.daetangle)
    `java-gradle-plugin`
}

kotlin {
    compilerOptions {
        languageVersion.set(KotlinVersion.KOTLIN_2_5)
        apiVersion.set(KotlinVersion.KOTLIN_2_4)
    }
}

repositories {
    mavenCentral()
    mavenLocal()
}

dependencies {
    implementation(libs.gson)
    implementation(libs.guava)
}

sourceSets.main {
    kotlin.srcDir(file("src"))
}

gradlePlugin {
    plugins {
        create("simplePlugin") {
            id = "at.skyhanni.shared-variables"
            implementationClass = "at.skyhanni.sharedvariables.NoOp"
        }
    }
}
