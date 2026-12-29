plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Версия — как у телефонного приложения (номер сборки GitHub Actions).
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "app.calstats.wear"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.calstats.brazhnik"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("KEYSTORE_PATH") ?: rootProject.file("app/release.keystore").absolutePath)
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "calstats"
            keyAlias = System.getenv("KEY_ALIAS") ?: "calstats"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "calstats"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
    implementation("androidx.wear.tiles:tiles:1.4.0")
    implementation("androidx.wear.protolayout:protolayout:1.2.0")
    implementation("com.google.guava:guava:33.2.1-android")
    implementation("androidx.wear:wear:1.2.0")
}
