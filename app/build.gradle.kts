plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}

android {
    namespace = "com.okumayazma.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.okumayazma.app"
        minSdk = 23
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        noCompress += "wav"
    }

    val releaseStore = providers.environmentVariable("OKUMA_RELEASE_STORE").orNull
    if (releaseStore != null) {
        val releasePassword = providers.environmentVariable("OKUMA_RELEASE_PASSWORD").get()
        signingConfigs.create("localRelease") {
            storeFile = file(releaseStore)
            storePassword = releasePassword
            keyAlias = "okuma-yazma"
            keyPassword = releasePassword
        }
        buildTypes.named("release") {
            signingConfig = signingConfigs.getByName("localRelease")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.compose.material3:material3")
}
