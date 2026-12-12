plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// GitHub Actions sets GITHUB_RUN_NUMBER, so every build gets a higher version
// and installs cleanly over the previous one.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.shortcutgestures.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shortcutgestures.app"
        minSdk = 26
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    // The CI workflow provides a stable signing key (see .github/workflows/build.yml),
    // so each new APK installs as an update over the previous one.
    val keystorePath = System.getenv("SIGNING_KEYSTORE")
    val keystorePass = System.getenv("SIGNING_PASSWORD").takeUnless { it.isNullOrEmpty() } ?: "android"
    signingConfigs {
        if (keystorePath != null && file(keystorePath).exists()) {
            create("sideload") {
                storeFile = file(keystorePath)
                storePassword = keystorePass
                keyAlias = System.getenv("SIGNING_ALIAS") ?: "sideload"
                keyPassword = keystorePass
            }
        }
    }
    val signing = signingConfigs.findByName("sideload") ?: signingConfigs.getByName("debug")

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signing
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
