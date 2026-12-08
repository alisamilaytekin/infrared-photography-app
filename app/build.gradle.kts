import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.alisamilaytekin.spectras"
    compileSdk = 36

    val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
    val explicitVersionCode = System.getenv("PLAY_VERSION_CODE")?.toIntOrNull()
    val versionFile = rootProject.file("VERSION")
    val fileVersion = if (versionFile.exists()) versionFile.readText().trim().ifBlank { "5.1" } else "5.1"
    val resolvedVersionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: fileVersion

    defaultConfig {
        applicationId = "com.alisamilaytekin.spectras"
        minSdk = 24
        targetSdk = 36
        versionCode = explicitVersionCode ?: (200 + ciRunNumber)
        versionName = resolvedVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("spectrasRelease") {
            val envStorePath = System.getenv("PLAY_KEYSTORE_PATH")
            val envStoreFile = envStorePath?.takeIf { it.isNotBlank() }?.let { file(it) }
            val envStorePassword = System.getenv("PLAY_KEYSTORE_PASSWORD")
            val envKeyPassword = System.getenv("PLAY_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: envStorePassword
            val localUploadKeystore = file("../.secrets-local/spectras-upload.jks")
            if (envStoreFile != null && envStoreFile.exists() && !envStorePassword.isNullOrBlank() && !envKeyPassword.isNullOrBlank()) {
                storeFile = envStoreFile
                storePassword = envStorePassword
                keyAlias = System.getenv("PLAY_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "spectras"
                keyPassword = envKeyPassword
            } else if (!envStorePassword.isNullOrBlank() && !envKeyPassword.isNullOrBlank() && localUploadKeystore.exists()) {
                storeFile = localUploadKeystore
                storePassword = envStorePassword
                keyAlias = System.getenv("PLAY_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "spectras"
                keyPassword = envKeyPassword
            }
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../AndroidManifest.xml")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("spectrasRelease")
            ndk {
                debugSymbolLevel = "FULL"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        htmlReport = true
        xmlReport = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

gradle.taskGraph.whenReady {
    val packagingRelease = allTasks.any { task ->
        val n = task.name
        n.equals("assembleRelease", ignoreCase = true) ||
            n.equals("bundleRelease", ignoreCase = true) ||
            n.equals("packageRelease", ignoreCase = true) ||
            n.equals("packageReleaseBundle", ignoreCase = true) ||
            n.equals("signReleaseBundle", ignoreCase = true) ||
            n.equals("validateSigningRelease", ignoreCase = true)
    }
    if (packagingRelease) {
        val releaseConfig = android.signingConfigs.getByName("spectrasRelease")
        val releaseStore = releaseConfig.storeFile
        if (
            releaseStore == null ||
            !releaseStore.exists() ||
            releaseConfig.storePassword.isNullOrBlank() ||
            releaseConfig.keyPassword.isNullOrBlank()
        ) {
            throw org.gradle.api.GradleException(
                "Release packaging/signing requires a valid private keystore " +
                    "(set PLAY_KEYSTORE_PATH / PLAY_KEYSTORE_PASSWORD / PLAY_KEY_PASSWORD or configure .secrets-local/spectras-upload.jks)."
            )
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("com.google.android.play:review-ktx:2.0.2")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
