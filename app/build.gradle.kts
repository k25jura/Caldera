plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val updateRepository = providers.gradleProperty("calderaReleaseRepository").orElse("k25jura/Caldera").get()
val releaseVersionCode = 103
require(updateRepository.matches(Regex("[A-Za-z0-9-]+/[A-Za-z0-9_.-]+"))) {
    "calderaReleaseRepository must be a GitHub owner/repository"
}

android {
    namespace = "io.github.expressivevulcan"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.expressivevulcan"
        minSdk = 26
        targetSdk = 37
        versionCode = releaseVersionCode
        versionName = "1.0.2.1"
        buildConfigField("String", "UPDATE_REPOSITORY", "\"$updateRepository\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Installs beside the real app with its own data, so device tests cannot touch a pairing.
    buildTypes {
        // What the phone should run. Debug builds run Compose interpreted and unoptimised, which is most
        // of the lag at startup and in the calendar. Signed with the debug key, so it installs over a debug
        // build in place and keeps the pairing.
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
        create("qa") {
            initWith(getByName("debug"))
            // Opt in for isolated device tests when the tester already uses Caldera QA.
            applicationIdSuffix = if (providers.gradleProperty("calderaIsolatedQa").orNull == "true") ".device.qa" else ".qa"
            matchingFallbacks += "debug"
        }
    }
    testBuildType = "qa"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-stability.conf"))
}

// Lets the connected-device suite make a same-package, same-signer update fixture.
if (providers.gradleProperty("calderaQaNext").orNull == "true") {
    androidComponents.onVariants(androidComponents.selector().withBuildType("qa")) { variant ->
        variant.outputs.forEach {
            it.versionCode.set(releaseVersionCode + 1)
            it.versionName.set("1.0.3")
        }
    }
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

dependencies {
    implementation(project(":vulcan-data"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.material.kolor)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
    add("qaImplementation", libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    add("qaImplementation", libs.androidx.compose.ui.test.manifest)
}
