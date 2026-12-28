import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// 版本号：versionName 唯一来源是 gradle/libs.versions.toml 的 appVersionName；versionCode 为本地常量。
val appVersionCode = 2

// 发布签名：密钥与口令在仓库根目录的 keystore.properties（已进 .gitignore）。
val keystorePropertiesFile = rootProject.file("keystore.properties")
val releaseSigningReady = keystorePropertiesFile.exists()
val keystoreProperties = Properties().apply {
    if (releaseSigningReady) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

// golden 截图输出到源码树，可在 record/verify 间复用。
roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
}

// 截图测试只在 Roborazzi 任务下执行，普通单测排除，避免 Robolectric 初始化影响其他测试。
gradle.taskGraph.whenReady {
    val roborazziTaskPrefixes = listOf("recordRoborazzi", "verifyRoborazzi", "compareRoborazzi")
    val runsRoborazzi = allTasks.any { task -> roborazziTaskPrefixes.any { task.name.startsWith(it) } }
    tasks.withType<Test>().configureEach {
        filter {
            if (runsRoborazzi) {
                includeTestsMatching("com.liyifan.onewake.ui.screenshots.ScreenshotTest")
            } else {
                excludeTestsMatching("com.liyifan.onewake.ui.screenshots.ScreenshotTest")
            }
        }
    }
    val releaseTaskNames = listOf("assembleRelease", "bundleRelease")
    if (!releaseSigningReady && allTasks.any { it.name in releaseTaskNames }) {
        throw GradleException("缺少 keystore.properties：请先按 07-MVP规格.md §11.2 生成发布密钥与 keystore.properties")
    }
}

android {
    namespace = "com.liyifan.onewake"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.liyifan.onewake"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = libs.versions.appVersionName.get()
    }

    signingConfigs {
        create("release") {
            if (releaseSigningReady) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseSigningReady) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperties["robolectric.graphicsMode"] = "NATIVE"
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                it.maxHeapSize = "2048m"
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.work.runtime.ktx)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
