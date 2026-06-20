import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.convo.assistant"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.convo.assistant"
        minSdk = 26          // sherpa-onnx native libs + foreground mic service
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        // Keep only the ABIs sherpa-onnx ships .so files for, to shrink the APK.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // sherpa AAR already contains the .so; do not compress models.
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    // ---- sherpa-onnx (local offline ASR + speaker recognition + VAD) ----
    // No Maven artifact / AAR is published for Android. The CI workflow vendors
    // it before building: native .so into app/src/main/jniLibs/ (auto-packaged
    // by AGP) and the Kotlin API source into
    // app/src/main/java/com/k2fsa/sherpa/onnx/. See the workflow and README.
    // ---- Compose ----
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    // ---- Coroutines ----
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // ---- Settings persistence ----
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // ---- LLM HTTP client + JSON ----
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")
    implementation("org.jetbrains.kotlin:kotlin-reflect:2.0.20")
}
