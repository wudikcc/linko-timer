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

// 版本号默认取 git tag 里版本最高的一个（形如 v0.2.4），本地构建无需手改；CI 仍可用 LINKO_VERSION_* 覆盖。
// 没有 git 仓库、没有合法 tag（源码包 / 浅克隆）时回退到 0.1.0。
fun gitTagVersion(): String = runCatching {
    providers.exec {
        commandLine("git", "tag", "--list", "--sort=-v:refname")
        isIgnoreExitValue = true
    }.standardOutput.asText
        .map { it.lineSequence().firstOrNull().orEmpty().trim().removePrefix("v") }
        .filter { Regex("""^\d+\.\d+\.\d+$""").matches(it) }
        .get()
}.getOrDefault("0.1.0")

val tagVersionName = gitTagVersion()

// 与 release.yml 保持一致：MAJOR * 1000000 + MINOR * 1000 + PATCH。
val tagVersionCode = tagVersionName.split(".").let { (major, minor, patch) ->
    major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt()
}

val ciVersionCode = releaseValue("LINKO_VERSION_CODE", "linkoVersionCode")?.toIntOrNull() ?: tagVersionCode
val ciVersionName = releaseValue("LINKO_VERSION_NAME", "linkoVersionName") ?: tagVersionName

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
        debug {
            // 测试包与正式版并存：独立包名 + 独立数据，安装时不会覆盖正式版。
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
        }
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
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
