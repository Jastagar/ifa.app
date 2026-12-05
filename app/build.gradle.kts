plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ifanotif.ifanotif"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.ifanotif.ifanotif"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.1")
    implementation("androidx.activity:activity-compose:1.8.0")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("com.github.wendykierp:JTransforms:3.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
// The avatar's character and animations come from Aikeya (github.com/aikeyaorg/aikeya), pinned to one commit.
// They are downloaded into the app's assets on the first build and kept out of git: the model's licence
// lets anyone use it but not redistribute it.
val aikeyaCommit = "640fd29b411ed3ace5725c124eb3dbd5a467d2b2"
val aikeyaFiles = listOf("models/utsuwa.vrm", "animations/talking.vrma") +
    listOf("idle", "idle_2", "idle_3", "idle_4", "idle_5").map { "animations/$it.vrma" }
val fetchAvatar by tasks.registering {
    val outDir = file("src/main/assets/avatar/aikeya")
    doLast {
        for (path in aikeyaFiles) {
            val target = File(outDir, path)
            if (target.length() > 0) continue
            target.parentFile.mkdirs()
            val part = File(target.path + ".part")
            try {
                uri("https://raw.githubusercontent.com/aikeyaorg/aikeya/$aikeyaCommit/static/$path").toURL()
                    .openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
                part.renameTo(target)
            } catch (e: Exception) {
                part.delete()
                logger.warn("Avatar: couldn't download $path (${e.message}); the Avatar tab will say so.")
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(fetchAvatar) }
