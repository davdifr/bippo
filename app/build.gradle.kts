import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

val signing = Properties().apply {
    val file = rootProject.file("signing/signing.properties")
    // Without the permanent key the installed app could no longer be updated: better to stop here.
    require(file.exists()) { "signing/signing.properties is missing: restore the signing folder from your copy." }
    file.inputStream().use(::load)
}

android {
    namespace = "app.badgecheck"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // The app's first name: changing it would make it a different app, without the history already on the phone.
        applicationId = "app.badgecheck"
        minSdk = 33
        targetSdk = 36
        versionCode = 38
        versionName = "0.38"
    }

    signingConfigs {
        create("permanent") {
            storeFile = rootProject.file("signing/badgecheck.p12")
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("alias")
            keyPassword = signing.getProperty("password")
        }
    }

    buildTypes {
        // Same key for both: you can switch between them without uninstalling.
        debug { signingConfig = signingConfigs.getByName("permanent") }
        release { signingConfig = signingConfigs.getByName("permanent") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.play.services.location)
    implementation(libs.glance.appwidget)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    // For FileProvider, which lends the exported month to another app.
    implementation(libs.core)
    implementation(libs.lifecycle.runtime.compose)
    testImplementation(libs.junit)
}
