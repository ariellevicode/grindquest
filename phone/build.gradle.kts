import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "app.grindquest.phone"
    compileSdk = 36
    defaultConfig {
        // The phone and the watch app must share this id and the signing key, or they can't sync.
        applicationId = "app.grindquest"
        minSdk = 28
        targetSdk = 36
        versionCode = providers.environmentVariable("BUILD_NUMBER").orNull?.toInt() ?: 1
        versionName = "0.1.$versionCode"
    }

    // The key never lives in the repository. Without one, a build on your own machine uses the debug key.
    val keyFile = providers.environmentVariable("SIGNING_FILE").orNull
    if (keyFile != null) signingConfigs.create("own") {
        storeFile = file(keyFile)
        storePassword = providers.environmentVariable("SIGNING_PASSWORD").get()
        keyAlias = providers.environmentVariable("SIGNING_ALIAS").get()
        keyPassword = providers.environmentVariable("SIGNING_PASSWORD").get()
    }
    buildTypes.getByName("release") {
        signingConfig = signingConfigs.getByName(if (keyFile != null) "own" else "debug")
        isMinifyEnabled = false
    }

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { checkReleaseBuilds = false }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":android-common"))
    implementation(libs.health.connect)
    implementation(libs.work)
    implementation(libs.camera.camera2)
    implementation(libs.camera.view)
    implementation(libs.guava) // The camera library answers with one of its classes, but does not pass it on. What is not used is left out of the app.
    // Reads the barcode on the phone itself. Google's own reader is heavier and reports its use to Google.
    implementation(libs.zxing)
    testImplementation(libs.junit)
}
