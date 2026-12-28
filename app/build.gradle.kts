plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "fr.widget.marseille"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.widget.marseille"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}
