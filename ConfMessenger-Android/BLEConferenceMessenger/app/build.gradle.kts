plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.chipco.confmessenger"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.chipco.confmessenger"
        minSdk = 26 // BLE peripheral (advertising) APIs are reliable from API 26+
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // Security: AndroidX Security for keystore-backed storage of session keys
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Bouncy Castle's lightweight (non-JCE-provider) API gives us X25519 that
    // works identically on every Android version back to API 26 (Android 8),
    // instead of relying on the OS's built-in crypto provider, which only
    // guarantees X25519 support from API 33 onward. This is what makes
    // Android 9 devices work correctly.
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
}
