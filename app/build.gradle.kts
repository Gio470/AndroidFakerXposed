import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release builds are signed with your own private key, which never goes in the repository. CI passes
// these four as environment variables (see .github/workflows/android.yml); a local build reads them
// from keystore.properties at the project root (git-ignored). Without all four, release builds come
// out unsigned. Debug builds keep the Android SDK's debug key.
val signingNames = listOf("SIGNING_STORE_FILE", "SIGNING_STORE_PASSWORD", "SIGNING_KEY_ALIAS", "SIGNING_KEY_PASSWORD")
val localSigning = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.reader()?.use { load(it) }
}
val signing = signingNames.associateWith { name ->
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: localSigning.getProperty(name)?.takeIf { it.isNotBlank() }
}
val hasSigning = signing.values.all { it != null }

android {
    namespace = "dev.gio.androidfakerxposed"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.gio.androidfakerxposed"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = rootProject.file(signing.getValue("SIGNING_STORE_FILE")!!)
                storePassword = signing.getValue("SIGNING_STORE_PASSWORD")
                keyAlias = signing.getValue("SIGNING_KEY_ALIAS")
                keyPassword = signing.getValue("SIGNING_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha06")
    implementation("com.google.android.material:material:1.12.0")
    implementation("io.github.kyant0:backdrop:1.0.6")
    compileOnly("de.robv.android.xposed:api:82")
}
