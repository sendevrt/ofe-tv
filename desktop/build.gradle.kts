import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
}

val localProps = Properties().apply {
    listOf("keystore.properties", "local.properties").forEach { name ->
        val f = rootProject.file(name)
        if (f.exists()) f.inputStream().use { load(it) }
    }
}

fun desktopProp(envKey: String, propKey: String, defaultValue: String = ""): String =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: defaultValue

val generateDesktopBuildConfig by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/source/buildConfig/main/kotlin")
    val apiKey = desktopProp("OFE_TV_POSTHOG_API_KEY", "posthogApiKey", "")
    val host = desktopProp("OFE_TV_POSTHOG_HOST", "posthogHost", "https://us.i.posthog.com")
    val sentryDsn = desktopProp("OFE_TV_SENTRY_DSN_DESKTOP", "sentryDsnDesktop", "")
    inputs.property("apiKey", apiKey)
    inputs.property("host", host)
    inputs.property("sentryDsn", sentryDsn)
    outputs.dir(outputDir)
    doLast {
        val dir = outputDir.get().asFile.resolve("com/ofetv/desktop")
        dir.mkdirs()
        dir.resolve("DesktopBuildConfig.kt").writeText(
            """
            package com.ofetv.desktop

            object DesktopBuildConfig {
                const val VERSION_NAME = "1.3.7"
                const val POSTHOG_API_KEY = "$apiKey"
                const val POSTHOG_HOST = "$host"
                const val SENTRY_DSN = "$sentryDsn"
            }
            """.trimIndent(),
        )
    }
}

kotlin {
    jvmToolchain(17)
    sourceSets {
        main {
            kotlin.srcDir(generateDesktopBuildConfig.map { it.outputs.files.singleFile })
        }
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.vlcj)
    implementation(libs.sentry.jvm)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "com.ofetv.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "OFE TV"
            packageVersion = "1.3.7"
            description = "OFE TV — Native Desktop IPTV & Live Media Player"
            vendor = "OFE TV Contributors"
            licenseFile.set(rootProject.file("LICENSE"))

            modules("java.instrument", "java.logging", "java.management", "java.naming", "java.sql", "jdk.unsupported")

            macOS {
                bundleID = "com.ofetv.desktop"
                iconFile.set(project.file("src/main/resources/icons/ofe_tv.icns"))
            }
            windows {
                menuGroup = "OFE TV"
                upgradeUuid = "8f4b2c71-41e3-4d9a-9f5c-0f3e7b9a1201"
                shortcut = true
                iconFile.set(project.file("src/main/resources/icons/ofe_tv.ico"))
            }
        }
    }
}
