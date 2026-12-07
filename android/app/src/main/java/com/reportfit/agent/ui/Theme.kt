package com.reportfit.agent.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 디자인 토큰. 웹(static/css 의 --teal, --navy …)과 같은 브랜드 색을 쓴다.
 * 피그마 변수와 이름을 맞춘다: docs/android/06-ux-design.md §3
 */
object Brand {
    val Teal = Color(0xFF27B6A4)
    val Teal600 = Color(0xFF1A8F81)
    val Teal50 = Color(0xFFE7F7F4)
    val Navy = Color(0xFF142B46)
    val Text2 = Color(0xFF475A70)
    val Text3 = Color(0xFF6B7C90)
    val Bg = Color(0xFFF4F7FA)
    val Surface = Color.White
    val Line = Color(0xFFE3E8EF)
    val LineStrong = Color(0xFFCDD6E1)
    val Amber = Color(0xFFF2A65A)
    val Warn = Color(0xFF94600F)
    val WarnBg = Color(0xFFFFF1DC)
    val Bad = Color(0xFFB3392A)
    val BadBg = Color(0xFFFCE9E6)
    val Ok = Color(0xFF1F7A4D)
    val OkBg = Color(0xFFE4F4EA)
}

/** 간격: 4의 배수만 쓴다 */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object Radius {
    val button = 16.dp
    val card = 20.dp
}

private val Colors = lightColorScheme(
    primary = Brand.Teal600, // 흰 글자 대비 4.5:1 이상
    onPrimary = Color.White,
    primaryContainer = Brand.Teal50,
    onPrimaryContainer = Brand.Navy,
    secondary = Brand.Navy,
    onSecondary = Color.White,
    background = Brand.Bg,
    onBackground = Brand.Navy,
    surface = Brand.Surface,
    onSurface = Brand.Navy,
    onSurfaceVariant = Brand.Text2,
    outline = Brand.LineStrong,
    outlineVariant = Brand.Line,
    error = Brand.Bad,
)

/** 글자는 크게: 본문 17sp. 불안한 상황의 사용자가 한 번에 읽도록 */
private val Type = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun ReportFitTheme(content: @Composable () -> Unit) {
    // 화면 그림과 문구가 밝은 배경 기준이라 밝은 테마로 고정한다.
    MaterialTheme(colorScheme = Colors, typography = Type, content = content)
}
