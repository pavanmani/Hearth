plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp) // runs Room's code generator while compiling
    alias(libs.plugins.room)
}

// The permanent signing key lives outside this folder, so it can't end up on GitHub.
// create-signing-key.sh makes it. Without it, only test builds can be installed.
val signing = File(System.getenv("HEARTH_SIGNING") ?: "${System.getProperty("user.home")}/hearth-signing")

android {
    // The package that generated code lives in.
    namespace = "com.pavanmani.hearth"
    // The Android version we compile against (which features the code may mention).
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // The app's permanent identity on the phone. Do not change it once real data is stored.
        applicationId = "com.pavanmani.hearth"
        // Oldest Android that can install it. 33 is Android 13, which the Galaxy S23 shipped with.
        minSdk = 33
        // The Android version whose behaviour we have tested against (the emulator is 36).
        targetSdk = 36
        versionCode = 6
        versionName = "0.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signing.resolve("hearth.jks").exists()) {
            create("release") {
                storeFile = signing.resolve("hearth.jks")
                storePassword = signing.resolve("password.txt").readText()
                keyAlias = "hearth"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            // R8 removes unused code and speeds up the rest, which keeps animations smooth.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // Test builds install as a separate app, so running tests can never touch your real data.
            applicationIdSuffix = ".debug"
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Room writes each version of the table layout here. Later versions use it to upgrade old data.
room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.glance.appwidget) // home screen widgets
    implementation(libs.work.runtime) // Glance uses it, but asks for an old version that crashes after R8
    implementation(libs.room.runtime)
    implementation(libs.sqlite.framework)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    ksp(libs.room.compiler)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.coroutines.test)
}
