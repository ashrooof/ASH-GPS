plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ashrooof.ashgps"
    compileSdk = 35

    lint { disable += "MockLocation" }

    defaultConfig {
        applicationId = "com.ashrooof.ashgps"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "0.8.0"
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.activity:activity:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
}
