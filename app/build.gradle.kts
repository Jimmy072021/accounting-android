import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun signingProp(propKey: String, envKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }

val releaseStorePath = signingProp("storeFile", "KEYSTORE_PATH")
val releaseStorePassword = signingProp("storePassword", "KEYSTORE_PASSWORD")
val releaseKeyAlias = signingProp("keyAlias", "KEY_ALIAS")
val releaseKeyPassword = signingProp("keyPassword", "KEY_PASSWORD")
val resolvedReleaseStoreFile = releaseStorePath?.let { path ->
    val direct = File(path)
    if (direct.isAbsolute) direct else rootProject.file(path)
}
val hasReleaseSigning = resolvedReleaseStoreFile != null &&
    resolvedReleaseStoreFile.exists() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()
val allowDebugReleaseSigning =
    (project.findProperty("allowDebugReleaseSigning")?.toString()?.toBooleanStrictOrNull() == true)

android {
    namespace = "com.example.accounting"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // B4/N5：改用專案專屬反向網域 applicationId（namespace 維持 com.example.accounting）
        applicationId = "io.github.jimmy072021.accounting"
        minSdk = 24
        targetSdk = 37
        versionCode = 15
        versionName = "1.1.4-beta.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // L-01：拆分 gms（含選配 ML Kit 截圖辨識，預設）與 foss（100% 純開源零專有二進位，相容 F-Droid / GPL-3.0）
    flavorDimensions += "distribution"
    productFlavors {
        create("gms") {
            dimension = "distribution"
            isDefault = true
        }
        create("foss") {
            dimension = "distribution"
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = resolvedReleaseStoreFile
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
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "src/main/keepRules/rules.keep"
            )
            signingConfig = when {
                hasReleaseSigning -> signingConfigs.getByName("release")
                allowDebugReleaseSigning -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
        warningsAsErrors = false
        disable += setOf(
            "GradleDependency",
            "NewerVersionAvailable",
            "AndroidGradlePluginVersion"
        )
    }

    sourceSets {
        // 僅於 debug / test / androidTest 納入 Room 匯出 schema，確保 MigrationTestHelper 可驗證各版本遷移且不進入 release APK
        getByName("debug") {
            assets.srcDirs("$projectDir/schemas")
        }
        getByName("test") {
            assets.srcDirs("$projectDir/schemas")
        }
        getByName("androidTest") {
            assets.srcDirs("$projectDir/schemas")
        }
    }
}

abstract class VerifyReleaseSigningConfigTask : DefaultTask() {
    @get:Input
    abstract val configured: Property<Boolean>

    @get:Input
    abstract val allowFallback: Property<Boolean>

    @TaskAction
    fun verify() {
        if (!configured.get() && !allowFallback.get()) {
            throw GradleException(
                "Release 建置缺少正式簽章設定（keystore.properties 或 KEYSTORE_* 環境變數），" +
                    "已中止建置以避免產出 debug 簽章 APK 導致已安裝用戶無法覆蓋更新。" +
                    "若僅為本機或 CI 的 R8 建置驗證，請明確加上 -PallowDebugReleaseSigning=true。"
            )
        }
    }
}

val verifyReleaseSigningTask = tasks.register<VerifyReleaseSigningConfigTask>("verifyReleaseSigningConfig") {
    configured.set(hasReleaseSigning)
    allowFallback.set(allowDebugReleaseSigning)
}

tasks.matching {
    (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.endsWith("Release")
}.configureEach {
    dependsOn(verifyReleaseSigningTask)
}

abstract class PackageNamedReleaseApkTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val apkFolder: DirectoryProperty

    @get:Internal
    abstract val builtArtifactsLoader: Property<BuiltArtifactsLoader>

    @get:Input
    abstract val outputFileName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copyApk() {
        val builtArtifacts = builtArtifactsLoader.get().load(apkFolder.get())
            ?: error("無法載入建置完成的 APK 產物")
        val targetDir = outputDir.get().asFile
        targetDir.deleteRecursively()
        targetDir.mkdirs()
        builtArtifacts.elements.forEach { element ->
            File(element.outputFile).copyTo(
                target = File(targetDir, outputFileName.get()),
                overwrite = true
            )
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val flavor = variant.flavorName.orEmpty()
        val apkName = if (flavor == "foss") {
            "Accounting-${android.defaultConfig.versionName}-foss.apk"
        } else {
            "Accounting-${android.defaultConfig.versionName}.apk"
        }
        val taskName = "packageNamed${variant.name.replaceFirstChar { it.uppercase() }}Apk"
        val copyTask = tasks.register<PackageNamedReleaseApkTask>(taskName) {
            builtArtifactsLoader.set(variant.artifacts.getBuiltArtifactsLoader())
            outputFileName.set(apkName)
            outputDir.set(layout.buildDirectory.dir("outputs/release-apk/$flavor"))
        }
        variant.artifacts.use(copyTask)
            .wiredWith(PackageNamedReleaseApkTask::apkFolder)
            .toListenTo(SingleArtifact.APK)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite.ktx)
    // L-01：專有 Google Play Services ML Kit 僅納入 gms 變體，foss 變體維持 100% 純開源相依
    "gmsImplementation"(libs.mlkit.text.recognition.chinese)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
