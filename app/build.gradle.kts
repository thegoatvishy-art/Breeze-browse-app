plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.breeze.browser"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.breeze.browser"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        resourceConfigurations += listOf("en")

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    val releaseKeystorePath = System.getenv("BREEZE_KEYSTORE_PATH").orEmpty().trim()
    val releaseKeystorePassword = System.getenv("BREEZE_KEYSTORE_PASSWORD").orEmpty()
    val releaseKeyAlias = System.getenv("BREEZE_KEY_ALIAS").orEmpty().trim()
    val releaseKeyPassword = System.getenv("BREEZE_KEY_PASSWORD").orEmpty()
    val requireReleaseSigning = System.getenv("BREEZE_REQUIRE_RELEASE_SIGNING").equals("true", ignoreCase = true)

    val hasReleaseSigning = releaseKeystorePath.isNotEmpty() &&
        file(releaseKeystorePath).isFile &&
        releaseKeystorePassword.isNotEmpty() &&
        releaseKeyAlias.isNotEmpty() &&
        releaseKeyPassword.isNotEmpty()

    if (requireReleaseSigning && !hasReleaseSigning) {
        throw GradleException(
            "Release signing is required (BREEZE_REQUIRE_RELEASE_SIGNING=true), " +
                "but one or more required environment variables are missing or the keystore file does not exist."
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
                storeFile = file(releaseKeystorePath)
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

    debugImplementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
