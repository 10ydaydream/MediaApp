// 顶层构建文件：只声明插件版本（apply false），具体配置在 :app 与 gradle/libs.versions.toml。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // 质量门禁：ktlint（格式）+ detekt（静态分析），由 app/build.gradle.kts 应用
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}
