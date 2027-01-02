plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val channel = providers.gradleProperty("channel").orElse("direct").get()
require(channel in setOf("preview","direct","play"))

android {
    namespace = "app.calmtv.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.calmtv.launcher"
        if (channel == "preview") applicationId = "app.calmtv.lab"
        buildConfigField("String", "CHANNEL", "\"$channel\"")
        val studioIncluded = channel == "direct" && providers.gradleProperty("includeStudio").orNull == "true"
        buildConfigField("boolean", "STUDIO_INCLUDED", studioIncluded.toString())
        val licenceKey = providers.gradleProperty("licencePublicKey").orElse("").get()
        require(licenceKey.matches(Regex("[A-Za-z0-9+/=]*")))
        buildConfigField("String", "LICENCE_KEY", "\"$licenceKey\"")
        minSdk = 26          // Android TV 8.0+, home-screen channels API
        targetSdk = 34
        // GitHub builds number themselves; the in-app updater compares this number with the latest release.
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = if (channel == "preview") "0.2-preview.$build" else "0.1.$build"
    }

    // One permanent key for every build, so updates install over the previous version.
    // On GitHub it comes from the SIGNING_KEYSTORE secret (see README).
    val keystorePath = System.getenv("SIGNING_KEYSTORE_FILE")
    signingConfigs {
        if (keystorePath != null) {
            create("calm") {
                storeFile = file(keystorePath)
                storeType = "PKCS12"
                storePassword = System.getenv("SIGNING_KEYSTORE_PASSWORD") ?: "calmlauncher"
                keyAlias = "calm"
                keyPassword = System.getenv("SIGNING_KEYSTORE_PASSWORD") ?: "calmlauncher"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystorePath != null) signingConfigs.getByName("calm") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    if (channel == "preview") sourceSets["main"].java.srcDir("src/preview/java")
    if (channel != "direct") sourceSets["main"].manifest.srcFile("src/$channel/AndroidManifest.xml")
    sourceSets["main"].java.srcDir(if (channel == "play") "src/play/java" else "src/nonplay/java")
    lint {
        // Lint warnings shouldn't block a personal sideload build.
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    if (channel == "play") implementation("com.android.billingclient:billing:8.0.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("androidx.palette:palette:1.0.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    testImplementation("junit:junit:4.13.2")
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0")   // thumbnails from YouTube's row
}
