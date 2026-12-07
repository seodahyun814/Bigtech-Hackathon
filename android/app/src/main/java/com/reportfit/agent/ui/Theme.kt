package com.reportfit.agent.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 디자인 연결점. 앱 화면은 모두 이 테마의 색·글꼴만 쓴다.
 * 디자이너는 이 파일(색·글꼴)과 Components.kt(버튼·카드 모양)만 바꾸면 기능 코드를 건드리지 않고 화면을 바꿀 수 있다.
 * 수집 오버레이 색은 res/values/overlay.xml.
 */
object Brand {
    val Primary = Color(0xFFFF7A3D)
    val OnPrimary = Color.White
    val Navy = Color(0xFF1F2430)
    val Surface = Color(0xFFFFFBF8)
    val Warning = Color(0xFFB3261E)
}

private val Light = lightColorScheme(
    primary = Brand.Primary,
    onPrimary = Brand.OnPrimary,
    secondary = Brand.Navy,
    onSecondary = Color.White,
    background = Brand.Surface,
    surface = Brand.Surface,
    error = Brand.Warning,
)

private val Dark = darkColorScheme(
    primary = Brand.Primary,
    onPrimary = Brand.OnPrimary,
    secondary = Color(0xFFB9C1D6),
    error = Color(0xFFF2B8B5),
)

@Composable
fun ReportFitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Typography(), content = content)
}
