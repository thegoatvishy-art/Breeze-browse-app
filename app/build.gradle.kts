import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.breeze.browser"
    compileSdk = 35

    val rawVersionName = System.getenv("BREEZE_VERSION_NAME")
        .orEmpty()
        .trim()
        .removePrefix("v")
        .ifBlank { "1.0.0" }
    val semverRegex = Regex("""^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$""")
    val semverMatch = semverRegex.matchEntire(rawVersionName)
        ?: throw GradleException(
            "Invalid BREEZE_VERSION_NAME '$rawVersionName'. Expected stable SemVer format MAJOR.MINOR.PATCH (e.g., 1.2.1)."
        )
    val verMajor = semverMatch.groupValues[1].toInt()
    val verMinor = semverMatch.groupValues[2].toInt()
    val verPatch = semverMatch.groupValues[3].toInt()
    if (verMajor > 2146 || verMinor > 999 || verPatch > 999) {
        throw GradleException(
            "Version '$rawVersionName' exceeds Android versionCode bounds (major <= 2146, minor <= 999, patch <= 999)."
        )
    }
    // Deterministic monotonic mapping: MAJOR * 1,000,000 + MINOR * 1,000 + PATCH
    // Example: 1.0.0 -> 1000000 (upgrades cleanly from legacy versionCode 1), 1.2.1 -> 1002001, 2.0.0 -> 2000000
    val computedVersionCode = verMajor * 1_000_000 + verMinor * 1_000 + verPatch
    val rawVersionCode = System.getenv("BREEZE_VERSION_CODE").orEmpty().trim()
    if (rawVersionCode.isNotEmpty()) {
        val suppliedCode = rawVersionCode.toIntOrNull()
            ?: throw GradleException("Invalid BREEZE_VERSION_CODE '$rawVersionCode'. Expected integer.")
        if (suppliedCode != computedVersionCode) {
            throw GradleException(
                "BREEZE_VERSION_CODE ($suppliedCode) does not match computed versionCode ($computedVersionCode) for $rawVersionName."
            )
        }
    }

    defaultConfig {
        applicationId = "app.breeze.browser"
        minSdk = 26
        targetSdk = 35
        versionCode = computedVersionCode
        versionName = rawVersionName

        resourceConfigurations += listOf("en")

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    val releaseKeystorePath = System.getenv("BREEZE_KEYSTORE_PATH").orEmpty().trim()
    val releaseKeystoreBase64 = System.getenv("BREEZE_KEYSTORE_BASE64").orEmpty().trim()
    val releaseKeystorePassword = System.getenv("BREEZE_KEYSTORE_PASSWORD").orEmpty()
    val releaseKeyAlias = System.getenv("BREEZE_KEY_ALIAS").orEmpty().trim()
    val releaseKeyPassword = System.getenv("BREEZE_KEY_PASSWORD").orEmpty()
    val requireReleaseSigning = System.getenv("BREEZE_REQUIRE_RELEASE_SIGNING").equals("true", ignoreCase = true)

    val resolvedReleaseKeystoreFile = when {
        releaseKeystorePath.isNotEmpty() -> file(releaseKeystorePath).takeIf { it.isFile }
        releaseKeystoreBase64.isNotEmpty() -> {
            val decodedBytes = try {
                Base64.getDecoder().decode(releaseKeystoreBase64.filterNot { it.isWhitespace() })
            } catch (_: IllegalArgumentException) {
                throw GradleException(
                    "Invalid BREEZE_KEYSTORE_BASE64 value: unable to decode Base64 keystore content."
                )
            }
            if (decodedBytes.isEmpty()) {
                throw GradleException("BREEZE_KEYSTORE_BASE64 decoded to an empty keystore file.")
            }
            val tempKeystore = File(System.getProperty("java.io.tmpdir"), "breeze-release-local.jks")
            tempKeystore.writeBytes(decodedBytes)
            tempKeystore.setReadable(false, false)
            tempKeystore.setWritable(false, false)
            tempKeystore.setExecutable(false, false)
            tempKeystore.setReadable(true, true)
            tempKeystore.setWritable(true, true)
            tempKeystore.deleteOnExit()
            tempKeystore
        }
        else -> null
    }

    val hasReleaseSigning = resolvedReleaseKeystoreFile != null &&
        resolvedReleaseKeystoreFile.isFile &&
        releaseKeystorePassword.isNotEmpty() &&
        releaseKeyAlias.isNotEmpty() &&
        releaseKeyPassword.isNotEmpty()

    if (requireReleaseSigning && !hasReleaseSigning) {
        throw GradleException(
            "Release signing is required (BREEZE_REQUIRE_RELEASE_SIGNING=true), " +
                "but one or more required secrets (BREEZE_KEYSTORE_BASE64/PATH, BREEZE_KEYSTORE_PASSWORD, " +
                "BREEZE_KEY_ALIAS, BREEZE_KEY_PASSWORD) are missing or invalid."
        )
    }

    val localDebugKeystore = file("${rootDir}/debug.keystore")
    val hasLocalDebugKeystore = localDebugKeystore.isFile

    signingConfigs {
        create("debugConfig") {
            if (hasLocalDebugKeystore) {
                storeFile = localDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = resolvedReleaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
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
            // Production CI sets BREEZE_REQUIRE_RELEASE_SIGNING=true so unsigned/debug fallbacks are impossible.
            // Local preview builds without env vars retain standard debug signing for inspection only.
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            signingConfig = if (hasLocalDebugKeystore) {
                signingConfigs.getByName("debugConfig")
            } else {
                signingConfigs.getByName("debug")
            }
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
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/*.kotlin_module",
                "DebugProbesKt.bin"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.webkit:webkit:1.12.1")

    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-datasource:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")

    debugImplementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
