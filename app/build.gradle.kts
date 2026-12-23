import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

/**
 * The release key, from environment variables (CI) or from keystore.properties in the
 * project root (local builds; git-ignored). Without either, release builds come out unsigned.
 * See docs/RELEASING.md.
 */
val releaseKey: Map<String, String>? = run {
    val env = mapOf(
        "storeFile" to System.getenv("POCKET_QUEST_KEYSTORE"),
        "storePassword" to System.getenv("POCKET_QUEST_KEYSTORE_PASSWORD"),
        "keyAlias" to System.getenv("POCKET_QUEST_KEY_ALIAS"),
        "keyPassword" to System.getenv("POCKET_QUEST_KEY_PASSWORD"),
    )
    if (env.values.all { !it.isNullOrBlank() }) return@run env.mapValues { it.value!! }
    val file = rootProject.file("keystore.properties")
    if (!file.exists()) return@run null
    val props = Properties().apply { file.inputStream().use { load(it) } }
    val keys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    val missing = keys.filter { props.getProperty(it).isNullOrBlank() }
    require(missing.isEmpty()) { "keystore.properties is missing: ${missing.joinToString()}" }
    keys.associateWith { props.getProperty(it) }
}

android {
    namespace = "com.pocketquest.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pocketquest.launcher"
        minSdk = 26
        targetSdk = 36
        // Raise both for every release: Android refuses to update to a lower versionCode.
        versionCode = 6
        versionName = "0.6.0"
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = rootProject.file(releaseKey.getValue("storeFile"))
                storePassword = releaseKey.getValue("storePassword")
                keyAlias = releaseKey.getValue("keyAlias")
                keyPassword = releaseKey.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Installs beside the release build instead of clashing with its signature.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("screenshots.dir", layout.buildDirectory.dir("screenshots").get().asFile.path)
                it.maxHeapSize = "2g"
            }
        }
    }
    lint {
        abortOnError = true
        warningsAsErrors = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
