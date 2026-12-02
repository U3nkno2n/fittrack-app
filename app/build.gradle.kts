import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.compose.screenshot)
}

val releaseSigningFile = rootProject.file("keystore.properties")
val releaseSigningProperties = Properties()
var releaseSigningStore: File? = null
var releaseSigningError: String? = null

if (!releaseSigningFile.isFile) {
    releaseSigningError = "keystore.properties was not found at ${releaseSigningFile.absolutePath}."
} else {
    try {
        releaseSigningFile.inputStream().use { releaseSigningProperties.load(it) }
    } catch (error: Exception) {
        releaseSigningError =
            "keystore.properties at ${releaseSigningFile.absolutePath} could not be read: ${error.message}"
    }
}

if (releaseSigningError == null) {
    val missing = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .filter { releaseSigningProperties.getProperty(it).isNullOrBlank() }
    if (missing.isNotEmpty()) {
        releaseSigningError = "keystore.properties is missing ${missing.joinToString(", ")}."
    } else {
        val store = rootProject.file(releaseSigningProperties.getProperty("storeFile"))
        if (!store.isFile) {
            releaseSigningError = "the release keystore was not found at ${store.absolutePath}."
        } else {
            releaseSigningStore = store
        }
    }
}

android {
    namespace = "com.fittrack.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fittrack.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 3
        versionName = "1.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigningError == null) {
            val store = releaseSigningStore
            if (store != null) {
                val signing = maybeCreate("release")
                signing.storeFile = store
                signing.storePassword = releaseSigningProperties.getProperty("storePassword")
                signing.keyAlias = releaseSigningProperties.getProperty("keyAlias")
                signing.keyPassword = releaseSigningProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigningError == null) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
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
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }

    sourceSets {
        // The helpers of the persistence tests are shared by the unit tests and the device tests.
        getByName("test") {
            kotlin.srcDir("src/sharedTest/java")
        }
        getByName("androidTest") {
            kotlin.srcDir("src/sharedTest/java")
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        disable += "GradleDependency"
        disable += "AndroidGradlePluginVersion"
        disable += "NewerVersionAvailable"
    }

    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling.preview)
    screenshotTestImplementation(libs.compose.screenshot.api)
}

val validateReleaseSigning by tasks.registering {
    group = "verification"
    description = "Checks that the release signing configuration is complete."
    doLast {
        val problem = releaseSigningError
        if (problem != null) {
            throw GradleException(
                "Release signing is not configured: $problem " +
                    "Create ${releaseSigningFile.absolutePath} with storeFile, storePassword, keyAlias " +
                    "and keyPassword, then run ./gradlew assembleRelease."
            )
        }
        val store = releaseSigningStore
        if (store == null || !store.isFile) {
            throw GradleException(
                "Release signing is not configured: the release keystore is no longer available. " +
                    "Check storeFile in ${releaseSigningFile.absolutePath}."
            )
        }
    }
}

tasks.matching { it.name == "packageRelease" || it.name == "bundleRelease" }
    .configureEach { dependsOn(validateReleaseSigning) }

// The tests read the documentation, so a change of a document has to run them again.
tasks.withType<Test>().configureEach {
    inputs.files(rootProject.file("README.md"))
    inputs.files(rootProject.fileTree("docs") { include("**/*.md") })
}
