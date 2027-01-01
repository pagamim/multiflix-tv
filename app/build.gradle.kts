import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.kapt)
}

// Release signing key: local file (~/.multiflix-tv-release) or CI secrets written to a temp file.
val keystorePropertiesPath: String =
    providers.gradleProperty("multiflix.keystoreProperties").orNull
        ?: System.getenv("MULTIFLIX_KEYSTORE_PROPERTIES")
        ?: "${System.getProperty("user.home")}/.multiflix-tv-release/keystore.properties"
val keystoreProps = Properties().apply {
    val file = File(keystorePropertiesPath)
    if (file.exists()) FileInputStream(file).use { load(it) }
}
val releaseKeystoreFile: File? = keystoreProps.getProperty("storeFile")?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?.let { raw ->
        val direct = File(raw)
        if (direct.isAbsolute) direct else File(File(keystorePropertiesPath).parentFile, raw)
    }
    ?.takeIf { it.exists() }
val hasReleaseKey: Boolean =
    releaseKeystoreFile != null && !keystoreProps.getProperty("storePassword").isNullOrBlank()

android {
    namespace = "com.application.multiflix"
    compileSdk = 35

    defaultConfig {
        // Dev build (branch "dev"): separate app id so it installs beside the production app.
        applicationId = "com.application.multiflix.dev"
        minSdk = 23
        targetSdk = 35
        versionCode = (providers.gradleProperty("multiflix.versionCode").orNull ?: "10300").toInt()
        versionName = providers.gradleProperty("multiflix.versionName").orNull ?: "1.3.0-dev"

        buildConfigField("boolean", "DEV_BUILD", "true")
        buildConfigField("String", "SUPABASE_URL", "\"https://mkcyzocumhybzliaepby.supabase.co\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"sb_publishable_0w5RwhltKViQeOB2rFErQA_zTXs34UR\"")
        // Dev-only admin shortcut (server-side app_admins role is the real gate).
        buildConfigField("String", "DEV_ADMIN_EMAIL", "\"multiflixadmin@multiflix.com\"")
        buildConfigField("String", "DEV_ADMIN_PASSWORD", "\"flixadmin\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Signed with the release key (~/.multiflix-tv-release) or the CI secrets.
            // Falls back to the debug key only when no release keystore is available.
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "release" else "debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tvprovider)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    kapt(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.webkit)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.coil.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)
    implementation(libs.kotlinx.coroutines.android)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.test.core)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
