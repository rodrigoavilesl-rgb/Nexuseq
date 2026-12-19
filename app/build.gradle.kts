plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "cl.nexus.eq"
    compileSdk = 34
    defaultConfig {
        applicationId = "cl.nexus.eq.v2"
        minSdk = 28
        targetSdk = 34
        versionCode = 6
        versionName = "2.3.0"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    flavorDimensions += "feat"
    productFlavors {
        // full: incluye «Ahora suena» (pide Acceso a notificaciones). lite: sin ese permiso (esquiva Play Protect).
        create("full") {
            dimension = "feat"
            buildConfigField("boolean", "NOW_PLAYING", "true")
        }
        create("lite") {
            dimension = "feat"
            buildConfigField("boolean", "NOW_PLAYING", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
