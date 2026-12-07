plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.dsh.haswitch"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.dsh.haswitch"
        minSdk = 28
        targetSdk = 35
        versionCode = 8
        versionName = "1.3.0"
    }

    signingConfigs {
        val keystorePath = System.getenv("SIGNING_STORE_FILE")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("customRelease") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "android"
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "androiddebugkey"
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("customRelease")
                ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.okhttp)
    testImplementation(libs.junit)
}
