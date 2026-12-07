import java.util.Properties

plugins {
    id("com.android.application")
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
        versionCode = 1
        versionName = "1.0"
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../AndroidManifest.xml")
            java.srcDirs("../src")
            res.srcDirs("../res")
        }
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
