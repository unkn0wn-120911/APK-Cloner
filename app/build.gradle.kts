plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val updateApiUrl = providers.gradleProperty("apkClonerUpdateApiUrl")
    .orElse(providers.environmentVariable("APK_CLONER_UPDATE_API_URL"))
    .orElse("https://apk-cloner.vercel.app/api/update")
    .get()
val escapedUpdateApiUrl = updateApiUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val useReleaseSigning = providers.gradleProperty("useReleaseSigning").orNull == "true"

android {
    namespace = "com.unknown.apkcloner"
    compileSdk = 35
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    defaultConfig {
        applicationId = "com.unknown.apkcloner"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("appVersionCode").orElse("2").get().toInt()
        versionName = providers.gradleProperty("appVersionName").orElse("1.1.0").get()
        buildConfigField("String", "UPDATE_API_URL", "\"$escapedUpdateApiUrl\"")
    }
    if (useReleaseSigning) {
        signingConfigs.create("distribution") {
            storeFile = file(requireNotNull(System.getenv("APK_SIGNING_STORE_FILE")))
            storePassword = requireNotNull(System.getenv("APK_SIGNING_STORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("APK_SIGNING_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("APK_SIGNING_KEY_PASSWORD"))
        }
    }
    buildTypes {
        getByName("debug") {
            if (useReleaseSigning) {
                signingConfig = signingConfigs.getByName("distribution")
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core:1.15.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("io.github.reandroid:ARSCLib:1.3.5")
    implementation("com.android.tools.build:apksig:8.7.3")
    testImplementation("junit:junit:4.13.2")
}
