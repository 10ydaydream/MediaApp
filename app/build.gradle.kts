import io.gitlab.arturbosch.detekt.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jlleitschuh.gradle.ktlint.reporter.ReporterType

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

// 独立仓自带最小构建配置：不再依赖 AndroidToolkit 的 convention 插件（ADR_002 D3.5）。
// SDK 版本、Java/Kotlin 字节码级别与质量门禁阈值都在本文件与 gradle/libs.versions.toml 可见。
android {
    namespace = "com.daydreaminger.mediaapp"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.daydreaminger.mediaapp"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.compileSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0-m0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)

    // 播放内核 + MediaSession：M0 音频基线（M1 起加 media3-transformer / effect）
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    // M1：图片序列 + 音频 → MP4 导出；M2：media3-effect（缩放/旋转/色彩/叠加文字）
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)

    testImplementation(libs.junit)
}

// ---- 质量门禁（ktlint + detekt）---------------------------------------------
// 规则文件放在仓库根（.editorconfig / config/detekt/detekt.yml），与源码同仓版本化。
ktlint {
    android.set(true)
    ignoreFailures.set(false)
    outputToConsole.set(true)
    outputColorName.set("RED")
    reporters {
        reporter(ReporterType.PLAIN)
        reporter(ReporterType.SARIF)
    }
}

detekt {
    parallel = true
    // 白名单式配置：只跑 config/detekt/detekt.yml 里显式 active 的规则
    buildUponDefaultConfig = false
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
    source.setFrom(
        files(
            "src/main/java",
            "src/main/kotlin",
            "src/test/java",
            "src/test/kotlin",
        ),
    )
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = "17"
    reports.html.required.set(true)
    reports.sarif.required.set(true)
    reports.xml.required.set(false)
    reports.txt.required.set(false)
    reports.md.required.set(false)
}
