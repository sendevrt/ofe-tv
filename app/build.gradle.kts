import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.sentry.android.gradle)
}

val localKeystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
    }
}

val localProps = Properties().apply {
    val propsFile = rootProject.file("local.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
    }
}

fun signingProp(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: localKeystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

fun configProp(envKey: String, propKey: String, defaultValue: String = ""): String =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: localKeystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: defaultValue

android {
    namespace = "com.ofetv.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ofetv.app"
        minSdk = 21
        targetSdk = 35
        versionCode = 137
        versionName = "1.3.7"

        val posthogApiKey = configProp("OFE_TV_POSTHOG_API_KEY", "posthogApiKey", "")
        val posthogHost = configProp("OFE_TV_POSTHOG_HOST", "posthogHost", "https://us.i.posthog.com")
        val sentryDsn = configProp("OFE_TV_SENTRY_DSN_ANDROID", "sentryDsnAndroid", "")
        buildConfigField("String", "POSTHOG_API_KEY", "\"$posthogApiKey\"")
        buildConfigField("String", "POSTHOG_HOST", "\"$posthogHost\"")
        buildConfigField("String", "SENTRY_DSN", "\"$sentryDsn\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystorePath = signingProp("OFE_TV_KEYSTORE_PATH", "storeFile")
            if (!keystorePath.isNullOrBlank()) {
                val resolved = file(keystorePath).let { if (it.exists()) it else rootProject.file(keystorePath) }
                if (resolved.exists()) {
                    storeFile = resolved
                    storePassword = signingProp("OFE_TV_KEYSTORE_PASSWORD", "storePassword")
                    keyAlias = signingProp("OFE_TV_KEY_ALIAS", "keyAlias")
                    keyPassword = signingProp("OFE_TV_KEY_PASSWORD", "keyPassword")
                    enableV1Signing = true
                    enableV2Signing = true
                    enableV3Signing = true
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:epg"))
    implementation(project(":core:player"))
    implementation(project(":feature:tv"))
    implementation(project(":feature:mobile"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.posthog.android)
    implementation(libs.sentry.android)
    implementation(libs.sentry.compose.android)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

sentry {
    val hasAuthToken = !System.getenv("SENTRY_AUTH_TOKEN").isNullOrBlank()
    org.set(System.getenv("SENTRY_ORG") ?: "")
    projectName.set(System.getenv("SENTRY_PROJECT_ANDROID") ?: "ofe-tv-android")
    authToken.set(System.getenv("SENTRY_AUTH_TOKEN"))
    includeProguardMapping.set(hasAuthToken)
    autoUploadProguardMapping.set(hasAuthToken)
    uploadNativeSymbols.set(false)
    autoInstallation {
        enabled.set(false)
    }
    tracingInstrumentation {
        // Use explicit privacy-scrubbed spans instead of bytecode HTTP/URL instrumentation
        // so playlist URLs and credentials can never be captured automatically.
        enabled.set(false)
    }
}
