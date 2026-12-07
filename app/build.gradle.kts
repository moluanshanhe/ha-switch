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
        versionCode = 6
        versionName = "1.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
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
