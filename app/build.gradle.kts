plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
base.archivesName.set("FoldPush-v2.0.$runNumber-code${runNumber + 100}")

val releaseSigningValues = listOf(
    "PUSHHUB_KEYSTORE_FILE",
    "PUSHHUB_KEYSTORE_PASSWORD",
    "PUSHHUB_KEY_ALIAS",
    "PUSHHUB_KEY_PASSWORD",
).associateWith { System.getenv(it)?.takeIf(String::isNotBlank) }
val hasReleaseSigningValues = releaseSigningValues.values.any { it != null }
if (hasReleaseSigningValues && releaseSigningValues.values.any { it == null }) {
    throw GradleException("Set all PUSHHUB release signing variables to sign the release APK")
}

android {
    namespace = "com.krish.pushhub"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.krish.pushhub"
        minSdk = 29
        targetSdk = 34
        // Goes up with every GitHub build so Android always sees a newer version.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1) + 100
        versionName = "2.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    if (hasReleaseSigningValues) {
        signingConfigs {
            create("release") {
                storeFile = file(requireNotNull(releaseSigningValues["PUSHHUB_KEYSTORE_FILE"]))
                storePassword = requireNotNull(releaseSigningValues["PUSHHUB_KEYSTORE_PASSWORD"])
                keyAlias = requireNotNull(releaseSigningValues["PUSHHUB_KEY_ALIAS"])
                keyPassword = requireNotNull(releaseSigningValues["PUSHHUB_KEY_PASSWORD"])
            }
        }
    }

    buildTypes {
        debug {
            if (hasReleaseSigningValues) {
                signingConfig = signingConfigs.getByName("release")
            }
            // A debuggable build runs Compose noticeably slower. This one scrolls like a release build.
            isDebuggable = false
        }
        release {
            if (hasReleaseSigningValues) {
                signingConfig = signingConfigs.getByName("release")
            }
            // Minified and optimised: the smoothest build.
            isMinifyEnabled = true
            isShrinkResources = true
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

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.3")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
