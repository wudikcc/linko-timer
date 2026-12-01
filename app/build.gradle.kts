plugins {
    alias(libs.plugins.android.application)
}

// 正式签名只在配置了 keystore 时启用；未配置时 release 产出未签名包，避免误用 debug 签名发布。
// CI 通过环境变量注入（GitHub Secrets），本地可通过 gradle.properties 中的同名属性配置。
fun releaseValue(envName: String, propertyName: String): String? =
    providers.environmentVariable(envName)
        .orElse(providers.gradleProperty(propertyName))
        .orNull
        ?.takeIf { it.isNotBlank() }

val releaseStoreFile = releaseValue("LINKO_RELEASE_STORE_FILE", "linkoReleaseStoreFile")
val releaseStorePassword = releaseValue("LINKO_RELEASE_STORE_PASSWORD", "linkoReleaseStorePassword")
val releaseKeyAlias = releaseValue("LINKO_RELEASE_KEY_ALIAS", "linkoReleaseKeyAlias")
val releaseKeyPassword = releaseValue("LINKO_RELEASE_KEY_PASSWORD", "linkoReleaseKeyPassword")

// 版本号可由 CI 从 git tag 注入，未注入时保持默认。
val ciVersionCode = releaseValue("LINKO_VERSION_CODE", "linkoVersionCode")?.toIntOrNull() ?: 1
val ciVersionName = releaseValue("LINKO_VERSION_NAME", "linkoVersionName") ?: "0.1.0"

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
        versionCode = ciVersionCode
        versionName = ciVersionName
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
