plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.classicblocks.game"
    compileSdk = 35
    signingConfigs {
        create("shared") {
            storeFile = file(System.getenv("ANDROID_KEYSTORE_FILE") ?: "release-keystore.jks")
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }
    defaultConfig {
        applicationId = "com.classicblocks.game"
        minSdk = 26
        targetSdk = 35
        versionCode = 42
        versionName = "1.41"
        // 1.41 adds block-puzzle difficulty selection and symbol-collection campaign.
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("shared") }
        getByName("release") { signingConfig = signingConfigs.getByName("shared"); isMinifyEnabled = false }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
