plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.quando.client.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.quando.client.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":composeApp"))
}