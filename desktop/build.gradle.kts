import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

val osName = System.getProperty("os.name").lowercase()
val jfxClassifier = when {
    osName.contains("win") -> "win"
    osName.contains("mac") -> "mac"
    else -> "linux"
}
val javafxVersion = libs.versions.javafx.get()
val tinyAsrNativeResources = layout.buildDirectory.dir("tinyasr/native")
val osArch = System.getProperty("os.arch").lowercase()
val tinyAsrPlatform = when {
    osName.contains("win") -> "windows"
    osName.contains("mac") -> "macos"
    else -> "linux"
}
val tinyAsrNativeSubpath = when {
    osName.contains("win") -> "win32-x86-64/tinyasr.dll"
    osName.contains("mac") && (osArch.contains("aarch64") || osArch.contains("arm64")) -> "darwin-aarch64/libtinyasr.dylib"
    osName.contains("mac") -> "darwin-x86-64/libtinyasr.dylib"
    else -> "linux-x86-64/libtinyasr.so"
}

sourceSets {
    named("main") {
        resources.srcDir(tinyAsrNativeResources)
    }
}

tasks.named("processResources") {
    val nativeDir = tinyAsrNativeResources
    val subpath = tinyAsrNativeSubpath
    val platformName = tinyAsrPlatform
    val requireNative = (project.findProperty("requireTinyAsrNative") as? String)?.toBooleanStrictOrNull() == true
    doLast {
        val nativeLib = nativeDir.get().file(subpath).asFile
        if (!nativeLib.isFile) {
            val message = "TinyASR native library not found at ${nativeLib.absolutePath}. " +
                "On-device lyrics sync will be disabled in this desktop build until you run " +
                "`node .github/scripts/build_tinyasr.mjs $platformName` (requires Rust)."
            if (requireNative) {
                throw GradleException(message)
            } else {
                logger.warn("WARNING: $message")
            }
        }
    }
}

dependencies {
    implementation(project(":shared-core"))

    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.okhttp)
    implementation(libs.org.json)
    implementation(libs.zxing.core)
    implementation(libs.sqlite.jdbc)

    // Audio playback: JavaFX Media (M4A/AAC/MP3/WAV) + Java Sound SPI decoders (FLAC/OGG/MP3)
    implementation("org.openjfx:javafx-base:$javafxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-graphics:$javafxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-media:$javafxVersion:$jfxClassifier")
    implementation(libs.jflac.codec)
    implementation(libs.vorbisspi)
    implementation(libs.jorbis)
    implementation(libs.mp3spi)
    implementation(libs.jlayer)
    implementation(libs.jna)
    implementation(libs.jna.platform)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
}

compose.desktop {
    application {
        mainClass = "com.yasinjahantigh.logarhythm.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = "LogaRhythm"
            packageVersion = (System.getenv("GIT_TAG")?.removePrefix("v")?.substringBefore("-"))
                ?.takeIf { Regex("""\d+\.\d+\.\d+""").matches(it) }
                ?: "3.0.0"
            description = "LogaRhythm — Modern Offline-First Music Player, Lyrics, Smart Mixes & Sync"
            vendor = "LogaRhythm"

            modules("java.sql", "java.naming", "java.desktop", "java.logging", "java.instrument", "jdk.unsupported", "jdk.crypto.ec")

            windows {
                menu = true
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "9B7E4E5E-6D48-4C7A-A14B-27A4E4B0C319"
                iconFile.set(project.file("src/main/resources/icons/logarhythm.ico"))
            }

            linux {
                packageName = "logarhythm"
                debMaintainer = "yasinjahantigh@users.noreply.github.com"
                menuGroup = "AudioVideo"
                appCategory = "Audio"
                shortcut = true
                iconFile.set(project.file("src/main/resources/icons/logarhythm.png"))
            }
        }
    }
}
