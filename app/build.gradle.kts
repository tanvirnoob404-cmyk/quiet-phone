plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.quietphone"
    compileSdk = 35
    // One fixed key, so each new build installs over the last one without uninstalling.
    signingConfigs {
        getByName("debug") {
            storeFile = file("quietphone.keystore")
            storePassword = "quietphone"
            keyAlias = "quietphone"
            keyPassword = "quietphone"
        }
    }
    defaultConfig {
        applicationId = "app.quietphone"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.11"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/INDEX.LIST", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    implementation("com.anthropic:anthropic-java:3.16.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
