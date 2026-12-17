import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release signing: CI passes these as environment variables (from GitHub secrets); locally they can sit in
// the git-ignored local.properties. The keystore itself never goes in the repo (*.jks is ignored).
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun secret(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: localProps.getProperty(prop)?.takeIf { it.isNotBlank() }
val releaseKeystore = secret("DAYLINE_KEYSTORE", "dayline.keystore")

android {
    namespace = "dev.daybrief"
    compileSdk = 35

    defaultConfig {
        // Install ID (what Android, launchers and Obtainium see). The Kotlin package / namespace stays dev.daybrief.
        applicationId = "dayline.widget"
        minSdk = 31          // Android 12: rounded widget corners and Glance's best features
        targetSdk = 35
        // CI stamps every build: versionCode = workflow run number (always increasing, so each APK installs
        // over the last), versionName = the tag ("v0.2.0" -> "0.2.0") or "dev-<run>-<sha>" for rolling builds.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.1"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = secret("DAYLINE_KEYSTORE_PASSWORD", "dayline.keystorePassword")
                keyAlias = secret("DAYLINE_KEY_ALIAS", "dayline.keyAlias")
                keyPassword = secret("DAYLINE_KEY_PASSWORD", "dayline.keyPassword")
            }
        }
    }

    buildTypes {
        // Debug installs beside the release (own ID, "Dayline Debug" label from src/debug/res), so a local test
        // build never replaces the signed Obtainium install.
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            // Without a keystore (fork PRs, fresh clones) the release APK is simply left unsigned.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        // JVM unit tests: android.util.Log and other framework calls return defaults instead of throwing.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.mlkit.genai.prompt)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
