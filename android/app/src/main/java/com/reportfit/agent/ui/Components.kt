package com.reportfit.agent.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.reportfit.agent.R
import kotlinx.coroutines.delay

/*
 * 공통 컴포넌트. 피그마 컴포넌트와 이름을 맞춘다(docs/android/06-ux-design.md §4).
 * 화면 규칙: 한 화면에 한 가지 일 · 아래쪽 고정 버튼은 최대 2개 · 터치 영역 48dp 이상.
 */

private val STEP_LABELS = listOf("모으기", "확인", "정리", "결과")

/**
 * 화면 틀: [뒤로 + 단계 표시] / 스크롤되는 본문 / 아래 고정 버튼.
 * @param step 1~4. null 이면 단계 표시를 숨긴다(첫 화면·고지 화면).
 */
@Composable
fun Screen(
    step: Int? = null,
    onBack: (() -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Brand.Bg).safeDrawingPadding()) {
        if (onBack != null || step != null) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(end = Space.xl), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.padding(start = Space.xs)) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = "뒤로", tint = Brand.Navy)
                    }
                } else Spacer(Modifier.width(Space.xl))
                if (step != null) StepBar(step, Modifier.weight(1f))
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.xl, vertical = Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.l),
            content = content,
        )
        if (bottom != null) {
            Column(
                Modifier.fillMaxWidth().background(Brand.Bg).padding(horizontal = Space.xl, vertical = Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.s),
                content = bottom,
            )
        }
    }
}

/** 4단계 진행 막대: ▬▬ ▬▬ ▭▭ ▭▭  2/4 확인 */
@Composable
fun StepBar(step: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            repeat(4) { i ->
                Box(
                    Modifier.weight(1f).height(6.dp).clip(CircleShape)
                        .background(if (i < step) Brand.Teal else Brand.LineStrong),
                )
            }
        }
        Spacer(Modifier.width(Space.m))
        Text("$step/4 ${STEP_LABELS[step - 1]}", style = MaterialTheme.typography.labelMedium, color = Brand.Teal600)
    }
}

@Composable
fun Illustration(@DrawableRes res: Int, height: Dp = 180.dp, modifier: Modifier = Modifier) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.fillMaxWidth().height(height))
}

@Composable
fun Title(text: String, center: Boolean = false) {
    Text(
        text, style = MaterialTheme.typography.headlineMedium, color = Brand.Navy,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    )
}

@Composable
fun Lead(text: String, center: Boolean = false) {
    Text(
        text, style = MaterialTheme.typography.bodyLarge, color = Brand.Text2,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(Radius.button),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Brand.Teal600, disabledContainerColor = Brand.Line, disabledContentColor = Brand.Text3),
    ) {
        if (icon != null) { Icon(painterResource(icon), null, Modifier.size(20.dp)); Spacer(Modifier.width(Space.s)) }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(Radius.button),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        border = BorderStroke(1.5.dp, if (enabled) Brand.LineStrong else Brand.Line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Brand.Surface, contentColor = Brand.Navy),
    ) {
        if (icon != null) { Icon(painterResource(icon), null, Modifier.size(20.dp)); Spacer(Modifier.width(Space.s)) }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun LinkButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Brand.Teal600)
    }
}

/** 흰 카드 */
@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Radius.card)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Brand.Surface).border(1.dp, Brand.Line, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        content = content,
    )
}

/** 그림 + 제목 + 설명 + ›  (방법 고르기) */
@Composable
fun ChoiceTile(@DrawableRes illus: Int, title: String, desc: String, badge: String? = null, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(illus), null, Modifier.size(72.dp))
            Spacer(Modifier.width(Space.l))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
                    if (badge != null) {
                        Spacer(Modifier.width(Space.s))
                        Pill(badge)
                    }
                }
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
            }
            Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Brand.Text3)
        }
    }
}

@Composable
fun Pill(text: String, bg: Color = Brand.Teal50, fg: Color = Brand.Teal600) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = fg,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = Space.s, vertical = 2.dp),
    )
}

/** 동그라미 아이콘 + 문장 (고지 항목 등) */
@Composable
fun InfoRow(@DrawableRes icon: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        IconBadge(icon)
        Spacer(Modifier.width(Space.m))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Brand.Navy, modifier = Modifier.weight(1f).padding(top = 6.dp))
    }
}

@Composable
fun IconBadge(@DrawableRes icon: Int, bg: Color = Brand.Teal50, tint: Color = Brand.Teal600, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** 순서 안내: ① 그림 제목/설명 */
@Composable
fun StepRow(number: Int, title: String, desc: String? = null, @DrawableRes illus: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (illus != null) {
            Box {
                Image(painterResource(illus), null, Modifier.size(width = 112.dp, height = 84.dp))
                NumberDot(number, Modifier.align(Alignment.TopStart))
            }
        } else NumberDot(number)
        Spacer(Modifier.width(Space.l))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
            if (desc != null) Text(desc, style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
        }
    }
}

@Composable
private fun NumberDot(n: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(28.dp).clip(CircleShape).background(Brand.Navy), contentAlignment = Alignment.Center) {
        Text("$n", style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

enum class BannerKind { OK, WARN, INFO, ERROR }

@Composable
fun Banner(text: String, kind: BannerKind = BannerKind.INFO, onClose: (() -> Unit)? = null) {
    val (bg, fg, icon) = when (kind) {
        BannerKind.OK -> Triple(Brand.OkBg, Brand.Ok, R.drawable.ic_check)
        BannerKind.WARN -> Triple(Brand.WarnBg, Brand.Warn, R.drawable.ic_warning)
        BannerKind.INFO -> Triple(Brand.Teal50, Brand.Teal600, R.drawable.ic_shield)
        BannerKind.ERROR -> Triple(Brand.BadBg, Brand.Bad, R.drawable.ic_warning)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(start = Space.l, top = Space.m, bottom = Space.m, end = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Space.m))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.weight(1f))
        if (onClose != null) {
            IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), "닫기", tint = fg, modifier = Modifier.size(18.dp)) }
        }
    }
}

/** 초안 확인용 한 줄: 아이콘 · 이름 · 값(없으면 '비어 있어요') · 수정 */
@Composable
fun SummaryRow(@DrawableRes icon: Int, label: String, value: String, onClick: () -> Unit) {
    val missing = value.isBlank()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Space.m, horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, bg = if (missing) Brand.WarnBg else Brand.Teal50, tint = if (missing) Brand.Warn else Brand.Teal600)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
            Text(
                if (missing) "비어 있어요. 눌러서 입력하세요" else value,
                style = MaterialTheme.typography.titleMedium, color = if (missing) Brand.Warn else Brand.Navy,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(painterResource(R.drawable.ic_edit), "수정", tint = Brand.Text3, modifier = Modifier.size(20.dp))
    }
}

/** 큰 마이크 버튼. 듣는 동안 물결처럼 커졌다 작아진다 */
@Composable
fun MicButton(listening: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "mic").animateFloat(
        initialValue = 1f, targetValue = if (listening) 1.18f else 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse",
    )
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(148.dp).scale(pulse).clip(CircleShape).background(if (listening) Brand.Teal.copy(alpha = 0.25f) else Brand.Teal50))
        Surface(
            onClick = onClick, enabled = enabled, shape = CircleShape,
            color = if (enabled) Brand.Teal600 else Brand.LineStrong, shadowElevation = 6.dp,
            modifier = Modifier.size(112.dp).semantics { },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_mic), contentDescription = if (listening) "듣는 중" else "말로 시작하기", tint = Color.White, modifier = Modifier.size(48.dp))
            }
        }
    }
}

/** 기다리는 화면: 그림 + 제목 + 단계 문구가 차례로 바뀜. 뒤로 가기를 막는다 */
@Composable
fun BusyScreen(@DrawableRes illus: Int, title: String, steps: List<String>, footer: String) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(steps) {
        while (true) { delay(3500); index = (index + 1) % steps.size }
    }
    Column(
        Modifier.fillMaxSize().background(Brand.Bg).safeDrawingPadding().padding(Space.xl),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Illustration(illus, 200.dp)
        Spacer(Modifier.height(Space.xl))
        Title(title, center = true)
        Spacer(Modifier.height(Space.m))
        Text(steps[index], style = MaterialTheme.typography.bodyLarge, color = Brand.Teal600, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xl))
        LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = Brand.Teal, trackColor = Brand.LineStrong)
        Spacer(Modifier.height(Space.l))
        Text(footer, style = MaterialTheme.typography.bodyMedium, color = Brand.Text3, textAlign = TextAlign.Center)
    }
}

/** 빈 상태 */
@Composable
fun EmptyState(@DrawableRes illus: Int, title: String, desc: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = Space.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Illustration(illus, 160.dp)
        Text(title, style = MaterialTheme.typography.titleLarge, color = Brand.Navy, textAlign = TextAlign.Center)
        Text(desc, style = MaterialTheme.typography.bodyMedium, color = Brand.Text2, textAlign = TextAlign.Center)
    }
}
