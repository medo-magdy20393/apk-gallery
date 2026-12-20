import java.io.File
import java.io.IOException
import java.util.Properties
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.apkgallery"
    compileSdk = 35

    defaultConfig {
        // Local/debug builds keep the dev identity; the production release
        // applicationId is overridden per variant below. The Kotlin namespace
        // stays com.apkgallery so sources, components and generated classes
        // keep their existing package names.
        applicationId = "com.apkgallery"
        minSdk = 26
        targetSdk = 35
        // CI injects a monotonic VERSION_CODE (BASE 1000 + run * 100 + attempt,
        // see build-android-release.yml). Local builds keep the next 2.1.0 code.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 3
        versionName = "2.1.0"
        // Compose UI tests use JUnit4; register the AndroidX runner so the
        // instrumentation APK declares androidx.test.runner.AndroidJUnitRunner
        // instead of the legacy android.test.InstrumentationTestRunner.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Optional, git-ignored signing setup. When the file is absent we keep the
    // existing debug-key fallback so release builds stay side-loadable; when it
    // is present but broken we fail loudly instead of falling back.
    val keystorePropertiesFile = rootProject.file("keystore.properties")

    fun releaseSigningConfig() = if (keystorePropertiesFile.exists()) {
        if (!keystorePropertiesFile.isFile) {
            throw GradleException("keystore.properties must be a regular file.")
        }
        val props = Properties()
        try {
            keystorePropertiesFile.inputStream().use { props.load(it) }
        } catch (_: IOException) {
            throw GradleException("Cannot read keystore.properties.")
        } catch (_: IllegalArgumentException) {
            throw GradleException("Invalid keystore.properties format.")
        }

        fun required(name: String): String {
            val value = props.getProperty(name)
            if (value.isNullOrBlank()) {
                throw GradleException("keystore.properties is missing required property '$name'.")
            }
            return value
        }

        val storeFile = File(required("storeFile")).let {
            if (it.isAbsolute) it else keystorePropertiesFile.parentFile.resolve(it)
        }
        if (!storeFile.isFile) {
            throw GradleException(
                "keystore.properties 'storeFile' does not point to a file: ${storeFile.absolutePath}"
            )
        }

        signingConfigs.create("release") {
            this.storeFile = storeFile.canonicalFile
            storePassword = required("storePassword")
            keyAlias = required("keyAlias")
            keyPassword = required("keyPassword")
        }
    } else {
        project.logger.warn(
            "keystore.properties not found at ${keystorePropertiesFile.absolutePath}; " +
                "release builds are signed with the debug key (development fallback only)."
        )
        signingConfigs.getByName("debug")
    }

    val releaseSigning = releaseSigningConfig()
    val useUnsignedRelease = providers.gradleProperty("ciUnsignedRelease").orNull == "true"

    buildTypes {
        release {
            signingConfig = if (useUnsignedRelease) null else releaseSigning
            isMinifyEnabled = true
            isShrinkResources = true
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

// The approved production identity is com.eslam.apkgallery (locked for the
// downstream Esso Builder target). Debug and other development variants keep
// com.apkgallery so existing debug installs are not disrupted. applicationId
// is a variant property: build-type suffixes can only extend an ID, not
// replace it, so set the final ID per variant here. The Kotlin namespace above
// remains com.apkgallery — sources and manifest components are unaffected.
androidComponents {
    onVariants { variant ->
        variant.applicationId.set(
            if (variant.buildType == "release") {
                "com.eslam.apkgallery"
            } else {
                "com.apkgallery"
            }
        )
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.activity.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.video)
    implementation(libs.core.ktx)
    implementation(libs.exifinterface)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.work.runtime.ktx)
    ksp(libs.room.compiler)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
