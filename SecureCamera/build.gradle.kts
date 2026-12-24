import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.devtool.ksp)         // for room compiler
//    kotlin("plugin.serialization") version "2.3.0"
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
//    id("com.google.android.gms.oss-licenses-plugin")
}

configure<ApplicationExtension> {
    namespace = "io.github.toyota32k.secureCamera"
    compileSdk {
        // Compose 1.13 は 37.1 以上を要求する。"compileSdkMinor = 1" は効かず 37.0 のままになるため、minorApiLevel で指定する。
        version = release(37) { minorApiLevel = 1 }
    }

    signingConfigs {
        val properties = Properties()
        val localPropertiesFile = rootProject.file("local.properties")
        if (localPropertiesFile.exists()) {
            localPropertiesFile.inputStream().use { properties.load(it) }
        }

        val keyStorePath: String = properties.getProperty("key_store_path") ?: ""
        val password: String = properties.getProperty("key_password") ?: ""

        create("release") {
            storeFile = file(keyStorePath)
            storePassword = password
            keyAlias = "key0"
            keyPassword = password
        }
    }
    defaultConfig {
        applicationId = "io.github.toyota32k.secureCamera"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "2.40.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging {
        resources {
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/NOTICE.md"
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.activity.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
//    implementation(libs.androidx.work.runtime)
//    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.okhttp)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.kotrinx.coroutines.core)
    implementation(libs.gson)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

//    implementation("com.google.android.gms:play-services-oss-licenses:17.0.0")

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.view)

    implementation(libs.android.logger)
    implementation(libs.android.utilities)
    implementation(libs.android.compose.dialog)
    implementation(libs.android.compose.themes)
    implementation(libs.android.media.processor)
    implementation(libs.android.server)
    implementation(libs.android.media.player.compose)
    implementation(libs.android.media.editor)
    implementation(libs.android.worker)
    implementation(libs.zxing.android.embedded)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.bouncycastle.bcprov)
    implementation(libs.bouncycastle.bcpkix)

    implementation(project(path=":libCamera"))

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}