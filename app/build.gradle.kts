plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.attendancesystem"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.attendancesystem"
        minSdk = 26
        targetSdk = 36  // 36, not 37: Android 17 blocks local-network access for apps targeting 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)

    // Talks to the FastAPI backend (Phase 5)
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")

    // Scrollable lists (employee list, attendance records)
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    // Camera and face detection (face test, Phase 8)
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    implementation("androidx.camera:camera-mlkit-vision:1.6.2")
    implementation("com.google.mlkit:face-detection:16.1.7")
    // Needed by CameraX at compile time (fixes "CallbackToFutureAdapter not found")
    implementation("androidx.concurrent:concurrent-futures:1.3.0")
    // Runs the MobileFaceNet model (LiteRT is the new name of TensorFlow Lite)
    implementation("com.google.ai.edge.litert:litert:1.4.2")

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
