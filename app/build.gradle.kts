plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.malay.shelf"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.malay.shelf"
        minSdk = 33
        targetSdk = 36
        versionCode = 10
        versionName = "0.5.5"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing comes from the environment, so no secret is ever committed:
    //   SHELF_KEYSTORE, SHELF_KEYSTORE_PASSWORD, SHELF_KEY_ALIAS, SHELF_KEY_PASSWORD
    val releaseKeystore: String? = System.getenv("SHELF_KEYSTORE")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("SHELF_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SHELF_KEY_ALIAS")
                keyPassword = System.getenv("SHELF_KEY_PASSWORD")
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

    // Existing warnings live in lint-baseline.xml; anything new fails the build.
    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        warningsAsErrors = true
        // "Is something newer out?" checks change with time and machine; Dependabot tracks versions.
        disable += setOf("OldTargetApi", "AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
        checkReleaseBuilds = true
        htmlReport = true
    }

    // The release log shown in Settings is the CHANGELOG itself, copied in at build time.
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/changelog"))

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.uiautomator)
}

val changelogAsset = tasks.register<Copy>("changelogAsset") {
    from(rootProject.file("CHANGELOG.md"))
    into(layout.buildDirectory.dir("generated/changelog"))
}
tasks.named("preBuild") { dependsOn(changelogAsset) }
