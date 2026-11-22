import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Identifiants Strava lus dans local.properties (jamais commités).
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.kadenzo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kadenzo"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"

        buildConfigField("String", "STRAVA_CLIENT_ID", "\"${localProps.getProperty("strava.clientId", "")}\"")
        buildConfigField("String", "STRAVA_CLIENT_SECRET", "\"${localProps.getProperty("strava.clientSecret", "")}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // La bibliothèque ML Kit TTS (alpha) est compilée avec un Kotlin plus récent : on autorise sa lecture.
        freeCompilerArgs += listOf("-Xskip-metadata-version-check")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.health.connect:connect-client:1.1.0-alpha07")
    // ML Kit GenAI Text-to-Speech (alpha) : nouvelles voix neuronales de Google, Pixel 8+ / Galaxy S25+
    implementation("com.google.mlkit:genai-text-to-speech:1.0.0-alpha1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // org.json réel pour les tests JVM (Android n'en fournit que des stubs)
}
