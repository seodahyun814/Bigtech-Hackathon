pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "ReportFitAgent"
include(":app")
// 개발·시연용 가짜 채팅 앱. 실제 당근·카카오톡 없이 수집 흐름을 시험한다.
include(":testchat")
