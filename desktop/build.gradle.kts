import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
}

val build = providers.environmentVariable("BUILD_NUMBER").orNull ?: "1"

dependencies {
    implementation(project(":ui"))
    implementation(compose.desktop.currentOs)
    implementation(libs.coroutines.swing)
    implementation(libs.jna.platform)
    testImplementation(kotlin("test"))
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed", "skipped"); showStandardStreams = true; exceptionFormat = TestExceptionFormat.FULL }
}

compose.desktop.application {
    mainClass = "app.grindquest.desktop.MainKt"
    jvmArgs += listOf("-Xmx256m", "-Dgrindquest.version=0.1.$build")
    nativeDistributions {
        targetFormats(TargetFormat.Msi)
        packageName = "grindquest"
        packageVersion = "0.1.$build"
        description = "Healthy habits as a quest"
        // The last one is for the encryption most sites ask for, without which nothing can be looked up.
        modules("java.logging", "jdk.unsupported", "jdk.crypto.ec")
        windows {
            iconFile.set(file("icons/grindquest.ico"))
            perUserInstall = true
            menu = true
            shortcut = true
            // Windows recognises a newer version by this. Changing it would leave two installs behind.
            upgradeUuid = "c83f7336-6900-45a9-8f78-62a1ea3056ef"
        }
    }
}
