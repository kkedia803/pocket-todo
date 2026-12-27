plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("app.cash.paparazzi")
}

val releaseKeystore = providers.environmentVariable("POCKET_TODO_KEYSTORE").orNull
val releaseStorePassword = providers.environmentVariable("POCKET_TODO_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("POCKET_TODO_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("POCKET_TODO_KEY_PASSWORD").orNull
val signingInputs = listOf(releaseKeystore, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
require(signingInputs.all { it.isNullOrBlank() } || signingInputs.none { it.isNullOrBlank() }) {
    "Set all four POCKET_TODO signing variables or leave them all unset for an unsigned release build."
}

android {
    namespace = "io.github.kkedia803.pockettodo"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.kkedia803.pockettodo"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0-beta.2"
    }

    val releaseSigning = releaseKeystore?.takeIf { it.isNotBlank() }?.let { path ->
        signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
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
        buildConfig = true
    }
    // Robolectric tests need the app's resources.
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        // Keep the rendering environment consistent across developer machines and CI.
        it.systemProperty("user.language", "en")
        it.systemProperty("user.country", "US")
        it.systemProperty("user.timezone", "UTC")
    }
}

ksp {
    // Exported Room schemas: used to check every migration's SQL matches what Room expects.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Storage
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Daily automatic backup
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.work:work-testing:2.10.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.json:json:20240303") // android.jar's org.json is a stub in unit tests
}
