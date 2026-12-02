plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.ggshaown.opensourcestore"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ggshaown.opensourcestore"
        minSdk = 26
        targetSdk = 35
        versionCode = 10003
        versionName = "1.0.3"
    }
    val releaseStore = System.getenv("OSS_SIGNING_STORE")
    if (!releaseStore.isNullOrBlank()) {
        signingConfigs {
            create("official") {
                storeFile = file(releaseStore)
                storePassword = requireNotNull(System.getenv("OSS_SIGNING_STORE_PASSWORD"))
                keyAlias = requireNotNull(System.getenv("OSS_SIGNING_KEY_ALIAS"))
                keyPassword = requireNotNull(System.getenv("OSS_SIGNING_KEY_PASSWORD"))
            }
        }
        buildTypes.getByName("release") {
            signingConfig = signingConfigs.getByName("official")
            isDebuggable = false
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
}
