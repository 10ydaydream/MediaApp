// MediaApp 独立工程设置。
// 本仓不再 includeBuild AndroidToolkit：按 ADR_002，下游 App 只在真正需要库能力时
// 通过 JitPack tag 消费（当前 M0 无 Toolkit 依赖）。规则见 AndroidToolkit docs/adr/ADR_002。
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven(url = uri("https://maven.aliyun.com/repository/google"))
        maven(url = uri("https://maven.aliyun.com/repository/public"))
        google()
        mavenCentral()
        // M1 起如需 AndroidToolkit 的发布能力（KvStore / FeatureFlag / xlog 等），
        // 在此按 tag 解析 com.github.10ydaydream:*；当前不依赖。
        maven(url = uri("https://jitpack.io"))
    }
}

rootProject.name = "MediaApp"
include(":app")
