import com.android.build.api.artifact.SingleArtifact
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

// 日本語を含むパスも読めるよう、UTF-8 として読み込む
val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.reader(Charsets.UTF_8).use { load(it) }
    }
}

configure<ApplicationExtension> {
    namespace = "io.github.toyota32k.secureCamera"
    compileSdk {
        // Compose 1.13 は 37.1 以上を要求する。"compileSdkMinor = 1" は効かず 37.0 のままになるため、minorApiLevel で指定する。
        version = release(37) { minorApiLevel = 1 }
    }

    signingConfigs {
        val keyStorePath: String = localProperties.getProperty("key_store_path") ?: ""
        val password: String = localProperties.getProperty("key_password") ?: ""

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

// release APK のファイル名を "secureCamera-<versionName>-<versionCode>.apk" にする
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set(
                output.versionName.zip(output.versionCode) { name, code -> "secureCamera-$name-$code.apk" }
            )
        }

        // local.properties に apk_path があれば、assembleRelease の後に APK をそこへコピーする
        val apkPath = localProperties.getProperty("apk_path")?.trim()
        if (!apkPath.isNullOrEmpty()) {
            val copyReleaseApk = tasks.register("copyReleaseApk") {
                val apkDir = variant.artifacts.get(SingleArtifact.APK)
                val apkLoader = variant.artifacts.getBuiltArtifactsLoader()
                val destDir = File(apkPath)
                inputs.dir(apkDir)
                doLast {
                    if (!destDir.isDirectory) {
                        throw GradleException("apk_path のフォルダが見つかりません: $destDir")
                    }
                    apkLoader.load(apkDir.get())!!.elements.forEach {
                        val apk = File(it.outputFile)
                        val dest = apk.copyTo(destDir.resolve(apk.name), overwrite = true)
                        logger.lifecycle("APK をコピーしました: $dest")
                    }
                }
            }
            tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(copyReleaseApk) }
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

// .\gradlew.bat :secureCamera:assembleRelease