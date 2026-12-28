plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.julesmeister.staffless"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.julesmeister.staffless"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Personal sideload build: signed with the debug key so it installs over the debug app.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
    // The note-finding model is memory-mapped straight out of the APK, so it must stay uncompressed.
    androidResources { noCompress += listOf("tflite", "onnx") }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.haze)
    implementation(libs.haze.glass)
    // Plain background blur, which works on Android 12 (the glass refraction above needs 13).
    implementation(libs.haze.blur)
    // Applies Compose's bundled baseline profiles on sideloaded installs, so screens start precompiled.
    implementation(libs.androidx.profileinstaller)
    // Runs Spotify's Basic Pitch model (assets/basic_pitch.tflite), which finds the notes in a recording.
    implementation(libs.litert)
    implementation(libs.onnxruntime)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
