import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.expressivevulcan.keystore"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Pairing values for LiveGradesTest. They reach the runner as arguments and stay out of
        // source control; see live-test.properties.example.
        val liveTest = rootProject.file("live-test.properties")
        if (liveTest.isFile) {
            val properties = Properties().apply { liveTest.inputStream().use(::load) }
            properties.stringPropertyNames().forEach { name ->
                testInstrumentationRunnerArguments[name] = properties.getProperty(name).trim()
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":vulcan-hebe"))

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.core)
}
