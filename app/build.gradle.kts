plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.darklord.aieditor"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.darklord.aieditor"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            // Kotlin DSL mein minifyEnabled NAHI — isMinifyEnabled likhna hai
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    // viewModel() compose function needs THIS artifact — lifecycle-viewmodel-ktx
    // alone does NOT provide androidx.lifecycle.viewmodel.compose.viewModel().
    // Missing it fails at :app:compileDebugKotlin ("Unresolved reference 'compose'").
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // XML theme parent Theme.Material3.DayNight.NoActionBar lives in THIS
    // library, NOT in androidx.compose.material3. Without it the build fails
    // at :app:processDebugResources ("resource style/Theme.Material3... not found").
    implementation("com.google.android.material:material:1.12.0")

    // On-device video engine: scan (astats RMS + scene changes) + pro edit
    // (crop 9:16, grade, zoom, drawtext, sticker, amix).
    // ffmpeg-kit-full 8.1.9 (maintained fork) — on-device ffmpeg, no server, no upload.
    // arthenica is archived and its binaries were REMOVED from Maven Central
    // (6.0.LTS and 6.0-2 both 404). dev.ffmpegkit-maintained keeps the same
    // com.arthenica.ffmpegkit Java API, so no Kotlin code changes are needed.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.9")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
