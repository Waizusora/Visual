plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

val buildRustAndroid by tasks.registering(Exec::class) {
    val nativeSources = rootProject.layout.projectDirectory.dir("native/src")
    val nativeManifest = rootProject.layout.projectDirectory.file("native/Cargo.toml")
    val jniOutput = layout.projectDirectory.dir("src/main/jniLibs")

    inputs.dir(nativeSources)
    inputs.file(nativeManifest)
    outputs.file(jniOutput.file("arm64-v8a/libvisual_image_engine.so"))
    outputs.file(jniOutput.file("armeabi-v7a/libvisual_image_engine.so"))
    outputs.file(jniOutput.file("x86_64/libvisual_image_engine.so"))

    environment("ANDROID_NDK_HOME", android.sdkDirectory.resolve("ndk/30.0.16248370").absolutePath)
    environment("CARGO_NDK_PLATFORM", "30")
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a",
        "-t", "armeabi-v7a",
        "-t", "x86_64",
        "-o", jniOutput.asFile.absolutePath,
        "build", "--release",
        "--manifest-path", nativeManifest.asFile.absolutePath,
    )
}

tasks.named("preBuild").configure {
    dependsOn(buildRustAndroid)
}

android {
    namespace = "com.waizusora.visual"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    buildToolsVersion = "36.0.0"
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "com.waizusora.visual"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.room3.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.sqlite.framework)
    ksp(libs.room3.compiler)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
