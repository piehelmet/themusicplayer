import java.util.Properties

plugins {
    id("com.android.application")
}

/** Runs git in the repo; returns trimmed output or null when unavailable. */
fun gitOutput(vararg args: String): String? = try {
    val process = ProcessBuilder(listOf("git") + args)
        .directory(rootDir)
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
    if (process.waitFor() == 0 && output.isNotEmpty()) output else null
} catch (e: Exception) {
    null
}

// Release tags drive the APK version: v6.5 -> 6.5 / 60500. Builds from main
// between releases advertise the last tag with a -dev suffix.
val exactTag = gitOutput("describe", "--tags", "--exact-match")
val latestTag = exactTag ?: gitOutput("describe", "--tags", "--abbrev=0")
val tagVersion = (latestTag ?: "v1.0").removePrefix("v")
val appVersionName = if (exactTag != null) tagVersion else "$tagVersion-dev"
val appVersionCode = run {
    val parts = tagVersion.split(".").mapNotNull { it.toIntOrNull() }
    val major = parts.getOrElse(0) { 1 }
    val minor = parts.getOrElse(1) { 0 }
    val patch = parts.getOrElse(2) { 0 }
    major * 10000 + minor * 100 + patch
}

// The project keeps the original flat layout (src/, res/, AndroidManifest.xml)
// so file history stays readable; Gradle is just pointed at those folders.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.themusicplayer.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.themusicplayer.app"
        minSdk = 23
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../AndroidManifest.xml")
            java.srcDirs("../src")
            res.srcDirs("../res")
        }
    }

    lint {
        abortOnError = true
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword") ?: keystoreProps.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (keystoreProps.isNotEmpty()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            )
        }
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media:media:1.7.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// Publish the APK at the repo root, matching the previous build script so the
// README, install.cmd and release tooling keep working.
tasks.register("releaseApk") {
    dependsOn("assembleRelease")
    doLast {
        val dir = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val apk = dir.listFiles { f -> f.extension == "apk" }?.firstOrNull()
            ?: throw GradleException("No release APK produced in $dir")
        val target = rootProject.file("TheMusicPlayer.apk")
        apk.copyTo(target, overwrite = true)
        println("Copied ${apk.name} -> ${target.name} (${target.length()} bytes)")
    }
}

tasks.register("debugApk") {
    dependsOn("assembleDebug")
    doLast {
        val dir = layout.buildDirectory.dir("outputs/apk/debug").get().asFile
        val apk = dir.listFiles { f -> f.extension == "apk" }?.firstOrNull()
            ?: throw GradleException("No debug APK produced in $dir")
        val target = rootProject.file("TheMusicPlayer-debug.apk")
        apk.copyTo(target, overwrite = true)
        println("Copied ${apk.name} -> ${target.name} (${target.length()} bytes)")
    }
}
