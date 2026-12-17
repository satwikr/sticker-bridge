plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.satwikr.stickerbridge"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.satwikr.stickerbridge"
        minSdk = 23
        targetSdk = 35
        // Do not pin the APK to one handset. Package every native ABI provided by
        // the app's dependencies so common Android devices can install the same build.
        versionCode = 6
        versionName = "0.6.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("com.github.penfeizhou.android.animation:awebpencoder:3.0.5")
    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
