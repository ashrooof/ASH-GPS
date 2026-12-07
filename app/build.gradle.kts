plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseStoreFile = System.getenv("ASHGPS_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("ASHGPS_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ASHGPS_KEY_ALIAS")
val releaseKeyPassword = System.getenv("ASHGPS_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()


android {
    namespace = "com.ashrooof.ashgps"
    compileSdk = 35

    lint { disable += "MockLocation" }

    defaultConfig {
        applicationId = "com.ashrooof.ashgps"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.7.1"
    }


    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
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

gradle.taskGraph.whenReady {
    if (allTasks.any { it.path == ":app:assembleRelease" } && !hasReleaseSigning) {
        throw GradleException("Release signing is mandatory. Configure the four ASHGPS signing environment variables.")
    }
}
