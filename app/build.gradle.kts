import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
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
}

android {
    namespace = "com.liyifan.onewake"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.liyifan.onewake"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
