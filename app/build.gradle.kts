import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use(::load)
    }
}

val releaseStorePath: String? = keystoreProps.getProperty("storeFile")
    ?: System.getenv("KODA_KEYSTORE_PATH")
val releaseStorePassword: String? = keystoreProps.getProperty("storePassword")
    ?: System.getenv("KODA_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = keystoreProps.getProperty("keyAlias")
    ?: System.getenv("KODA_KEY_ALIAS")
val releaseKeyPassword: String? = keystoreProps.getProperty("keyPassword")
    ?: System.getenv("KODA_KEY_PASSWORD")

android {
    namespace = "dev.koda.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.koda.player"
        minSdk = 26
        targetSdk = 36
        versionCode = 24
        versionName = "1.1.1"
    }

    val enableAbiSplits = project.findProperty("kodaSplitApks")?.toString()?.toBoolean() == true
    if (enableAbiSplits) {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a")
                isUniversalApk = true
            }
        }
    }

    signingConfigs {
        if (!releaseStorePath.isNullOrBlank() &&
            !releaseStorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPassword.isNullOrBlank()
        ) {
            val candidateFile = rootProject.file(releaseStorePath)
            if (candidateFile.isFile) {
                create("release") {
                    storeFile = candidateFile
                    storePassword = releaseStorePassword
                    keyAlias = releaseKeyAlias
                    keyPassword = releaseKeyPassword
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(projects.core.model)
    implementation(projects.core.database)
    implementation(projects.core.designsystem)
    implementation(projects.core.playback)
    implementation(projects.data.library)
    implementation(projects.data.importer)
    implementation(projects.feature.library)
    implementation(projects.feature.playlists)
    implementation(projects.feature.importer)
    implementation(projects.feature.player)
    implementation(projects.feature.settings)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
