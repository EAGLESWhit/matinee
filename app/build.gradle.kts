import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}

val keystoreProps = Properties().apply {
    val keystorePropertiesFile = rootProject.file("keystore.properties")
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun prop(key: String, default: String = ""): String {
    return (localProps.getProperty(key) ?: System.getenv(key) ?: default)
        .replace("\"", "\\\"")
}

fun keystoreProp(key: String, envKey: String): String? {
    return (keystoreProps.getProperty(key) ?: System.getenv(envKey))?.takeIf { it.isNotBlank() }
}

android {
    namespace = "com.matinee.tv"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.matinee.tv"
        minSdk = 25
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }

        buildConfigField("String", "TMDB_API_KEY", "\"${prop("TMDB_API_KEY")}\"")
        buildConfigField("String", "TRAKT_CLIENT_ID", "\"${prop("TRAKT_CLIENT_ID")}\"")
        buildConfigField("String", "TRAKT_CLIENT_SECRET", "\"${prop("TRAKT_CLIENT_SECRET")}\"")
        buildConfigField("String", "MDBLIST_API_KEY", "\"${prop("MDBLIST_API_KEY")}\"")
        buildConfigField(
            "String",
            "LETTERBOXD_PROFILE_URL",
            "\"${prop("LETTERBOXD_PROFILE_URL", "https://boxd.it/16UQT")}\""
        )
        buildConfigField(
            "String",
            "UPDATE_MANIFEST_URL",
            "\"${prop("UPDATE_MANIFEST_URL", "https://github.com/EAGLESWhit/matinee/releases/latest/download/version.json")}\""
        )
    }

    signingConfigs {
        val storeFilePath = keystoreProp("storeFile", "KEYSTORE_PATH")
        val storePass = keystoreProp("storePassword", "KEYSTORE_PASSWORD")
        val alias = keystoreProp("keyAlias", "KEY_ALIAS")
        val keyPass = keystoreProp("keyPassword", "KEY_PASSWORD")
        if (storeFilePath != null && storePass != null && alias != null && keyPass != null) {
            create("release") {
                storeFile = rootProject.file(storeFilePath)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    applicationVariants.all {
        if (buildType.name == "release") {
            outputs.all {
                val outputImpl = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
                outputImpl.outputFileName = "matinee.apk"
            }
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
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)

    implementation(libs.coil.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.tink.android)
    implementation(libs.libvlc.all)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
