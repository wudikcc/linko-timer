plugins {
    alias(libs.plugins.android.application)
}

// 正式签名只在配置了 keystore 时启用；未配置时 release 产出未签名包，避免误用 debug 签名发布。
val releaseStoreFile = providers.gradleProperty("linkoReleaseStoreFile").orNull
val releaseStorePassword = providers.gradleProperty("linkoReleaseStorePassword").orNull
val releaseKeyAlias = providers.gradleProperty("linkoReleaseKeyAlias").orNull
val releaseKeyPassword = providers.gradleProperty("linkoReleaseKeyPassword").orNull

android {
    namespace = "com.cocplus.app"

    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.cocplus.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        create("release") {
            if (releaseStoreFile != null) {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":model"))
    implementation(project(":jsonimport"))
    implementation(project(":record"))
    implementation(project(":reminder"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)
    implementation(libs.kotlinx.coroutines.android)
}
