import java.io.File
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Version values can be overridden by the GitHub Release workflow using:
// ./gradlew -PappVersionName=vX.Y.Z -PappVersionCode=...
// For local builds they fall back to gradle.properties.
val appVersionCodeValue = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 1
val appVersionNameValue = providers.gradleProperty("appVersionName").orNull ?: "1.0.0"

// Release signing is intentionally only configured when a keystore is supplied
// through an environment variable (GitHub Actions) or local Gradle properties.
// This keeps secrets out of the repository while allowing unsigned local builds.
val releaseKeystorePath = providers.environmentVariable("LIGHTOS_KEYSTORE_PATH").orNull
    ?: providers.gradleProperty("lightosKeystorePath").orNull
val releaseKeystoreFile: File? = releaseKeystorePath?.takeIf { it.isNotBlank() }?.let { file(it) }
val releaseStorePassword = providers.environmentVariable("KEY_STORE_PASSWORD").orNull
    ?: providers.gradleProperty("lightosStorePassword").orNull
val releaseKeyAlias = providers.environmentVariable("KEY_ALIAS").orNull
    ?: providers.gradleProperty("lightosKeyAlias").orNull
val releaseKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull
    ?: providers.gradleProperty("lightosKeyPassword").orNull

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.letmemidd.lightos"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.letmemidd.lightos"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCodeValue
        versionName = appVersionNameValue

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            if (releaseKeystoreFile != null) {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/NOTICE.md", "META-INF/NOTICE", "META-INF/NOTICE.txt",
                "META-INF/LICENSE.md", "META-INF/LICENSE", "META-INF/LICENSE.txt",
                "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST"
            )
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
            if (releaseKeystoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // sherpa-onnx loads sibling native libs (onnxruntime) by
            // soname; legacy packaging extracts them side by side.
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.savedstate.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    // Scheduled agent jobs (v1.2.60): morning briefing + web watcher.
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // IMAP email reading for agents (v1.2.60), app-password based.
    implementation("com.sun.mail:android-mail:1.6.7") {
        exclude(group = "javax.activation")
    }
    // On-device OCR for photos/scanned pages attached as documents (v1.2.61).
    implementation("com.google.mlkit:text-recognition:16.0.0")
    // Own offline ASR: AAR fetched by CI into app/libs (see workflows).
    implementation(files("libs/sherpa-onnx.aar"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    testImplementation(libs.junit)
}
