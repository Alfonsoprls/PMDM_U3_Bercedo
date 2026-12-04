plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "es.prometeo.pmdm.ud3.e3"
    compileSdk = 35

    defaultConfig {
        applicationId = "es.prometeo.pmdm.ud3.e3"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        viewBinding = true
    }
    // Para que ExoPlayer pueda leer el .vtt de res/raw, no se debe comprimir en el APK
    androidResources {
        noCompress.add("vtt")
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
}
