plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// 서버 주소: 기본은 에뮬레이터에서 본 PC의 localhost. 실기기는 ./gradlew installDebug -PapiBaseUrl=http://192.168.0.10:8000
val apiBaseUrl = (findProperty("apiBaseUrl") as String?) ?: "http://10.0.2.2:8000"

android {
    namespace = "com.reportfit.agent"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.reportfit.agent"
        // AccessibilityService.takeScreenshot() 이 API 30 부터 제공된다.
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.2.0"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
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
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    // 접근성 트리에 글자가 안 보이는 화면(번개장터 번개톡 목록 등)에서 상대 이름을 찾기 위한 기기 내 글자 인식(모델 내장, 네트워크 불필요)
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
