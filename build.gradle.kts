buildscript {
    repositories { google() }
    dependencies {
        // The R8 bundled with AGP 8.13 predates Kotlin 2.4 and can't read its metadata.
        // Drop this pin once AGP is updated past it.
        classpath("com.android.tools:r8:9.6.3")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
