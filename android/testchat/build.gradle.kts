// 개발·시연용 가짜 채팅 앱. 실제 당근·카카오톡 계정 없이 수집 흐름(읽기·스크롤·캡처)을 시험한다.
// 대화 내용은 모두 지어낸 것이다. 디버그 빌드의 수집 서비스만 이 앱을 대상으로 삼는다.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.reportfit.testchat"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.reportfit.testchat"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
