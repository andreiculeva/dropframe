plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystore = System.getenv("DROPFRAME_KEYSTORE")

android {
    namespace = "io.github.andreiculeva.dropframe"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.andreiculeva.dropframe"
        minSdk = 29
        targetSdk = 35
        versionCode = 15
        versionName = "1.0.0"
    }

    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("DROPFRAME_KEYSTORE_PASSWORD")
            keyAlias = "dropframe"
            keyPassword = System.getenv("DROPFRAME_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro")
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources { noCompress += listOf("ttf") }
    lint { abortOnError = true; checkReleaseBuilds = false }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation(kotlin("test-junit"))
}
