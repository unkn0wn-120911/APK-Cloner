plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.unknown.apkcloner"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.unknown.apkcloner"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
}
