plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.dg.viewer"
    compileSdk = 37
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    defaultConfig {
        applicationId = "com.dgautomation.dg3dviewer"
        minSdk = 26
        targetSdk = 35
        ndk {
            abiFilters += setOf("arm64-v8a", "armeabi-v7a")
        }
        versionCode = 4
        versionName = "0.4.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.google.android.filament:filament-android:1.81.0")
    implementation("com.google.android.filament:gltfio-android:1.81.0")
    implementation("com.google.android.filament:filament-utils-android:1.81.0")
}
