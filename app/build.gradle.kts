plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.malay.nook"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.malay.nook"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    // Release signing comes from the environment, so no secret is ever committed:
    //   NOOK_KEYSTORE, NOOK_KEYSTORE_PASSWORD, NOOK_KEY_ALIAS, NOOK_KEY_PASSWORD
    val releaseKeystore: String? = System.getenv("NOOK_KEYSTORE")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("NOOK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NOOK_KEY_ALIAS")
                keyPassword = System.getenv("NOOK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Tighten abortOnError once the first CI run is clean.
    lint {
        abortOnError = false
        checkReleaseBuilds = true
        htmlReport = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
