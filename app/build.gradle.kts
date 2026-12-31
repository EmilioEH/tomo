plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

val tomoVersionCode = (
    providers.gradleProperty("tomo.versionCode").orNull
        ?: System.getenv("GITHUB_RUN_NUMBER")
        ?: "1"
    ).toIntOrNull()
    ?: throw GradleException("versionCode must be a positive integer.")

val tomoVersionName = providers.gradleProperty("tomo.versionName").orNull
    ?: "0.1.0-dev.$tomoVersionCode"

fun secretValue(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }

val requireReleaseSigning =
    providers.gradleProperty("tomo.requireReleaseSigning").orNull?.toBoolean() == true

val keystorePath = secretValue("TOMO_KEYSTORE_FILE")
val keystorePassword = secretValue("TOMO_KEYSTORE_PASSWORD")
val keyAliasValue = secretValue("TOMO_KEY_ALIAS")
val keyPasswordValue = secretValue("TOMO_KEY_PASSWORD")

val hasReleaseSigning = keystorePath != null &&
    keystorePassword != null &&
    keyAliasValue != null &&
    keyPasswordValue != null &&
    file(keystorePath).isFile

if (requireReleaseSigning && !hasReleaseSigning) {
    val missing = buildList {
        if (keystorePath == null) add("TOMO_KEYSTORE_FILE")
        else if (!file(keystorePath).isFile) add("TOMO_KEYSTORE_FILE (file not found)")
        if (keystorePassword == null) add("TOMO_KEYSTORE_PASSWORD")
        if (keyAliasValue == null) add("TOMO_KEY_ALIAS")
        if (keyPasswordValue == null) add("TOMO_KEY_PASSWORD")
    }
    throw GradleException(
        "Missing release signing configuration (${missing.joinToString(", ")}); " +
            "refusing to fall back to a debug key."
    )
}

android {
    namespace = "com.emilioeh.tomo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.emilioeh.tomo"
        minSdk = 34
        targetSdk = 35
        versionCode = tomoVersionCode
        versionName = tomoVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = file(checkNotNull(keystorePath))
                storePassword = checkNotNull(keystorePassword)
                keyAlias = checkNotNull(keyAliasValue)
                keyPassword = checkNotNull(keyPasswordValue)
            }
        }
    }

    buildTypes {
        // For the pretend phone: the code runs as fast as in the app he gets, which a debug build never does.
        if (providers.gradleProperty("tomo.fullSpeed").isPresent) debug { isDebuggable = false }
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

roborazzi {
    separateOutputDirs.set(true)
}

// The checks run on GitHub only, so its log has to say why a test failed.
tasks.withType<Test>().configureEach {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(project(":core:audio"))
    implementation(project(":core:profiles"))
    implementation(project(":data:midi"))
    implementation(project(":data:storage"))
    implementation(project(":data:audio"))
    debugImplementation(project(":core:fakes"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.window)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(project(":core:fakes"))
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)

    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
}
