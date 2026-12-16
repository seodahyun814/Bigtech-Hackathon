package com.reportfit.agent.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reportfit.agent.R
import com.reportfit.agent.store.EvidenceItem
import com.reportfit.agent.store.Masking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun kindLabel(item: EvidenceItem) = when (item.kind) {
    EvidenceItem.CHAT_SCROLL -> "채팅 대화"
    EvidenceItem.SINGLE_SCREEN -> "채팅 화면 한 장"
    EvidenceItem.GALLERY_IMAGE -> "사진"
    EvidenceItem.KAKAO_EXPORT -> "카톡 대화 파일"
    else -> item.kind
}

private fun kindIcon(item: EvidenceItem) = when (item.kind) {
    EvidenceItem.GALLERY_IMAGE -> R.drawable.ic_image
    EvidenceItem.KAKAO_EXPORT -> R.drawable.ic_file
    else -> R.drawable.ic_chat
}

fun itemDetail(item: EvidenceItem): String = listOfNotNull(
    item.sourceLabel,
    item.chat?.messages?.size?.takeIf { it > 0 }?.let { "메시지 ${it}개" },
    item.images.size.takeIf { it > 0 }?.let { "${it}장" },
).joinToString(", ")

/** 웹 결과 화면에 넘기는 자료 이름 */
fun itemTitle(item: EvidenceItem) = "${kindLabel(item)} (${itemDetail(item)})"

// ---------------- 2단계: 모은 자료 확인 ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(app: AppState) {
    val case by app.store.current.collectAsState()
    var opened by remember { mutableStateOf<String?>(null) }
    val m = case ?: return
    val kept = m.items.count { !it.excluded }

    fun send() = app.scope.launch {
        app.working = Working.EXTRACT
        app.notice = null
        runCatching { app.api.extract(m) { name -> app.store.file(m.caseId, name) } }
            .onSuccess { app.applyExtract(it); app.route = Route.DRAFT }
            .onFailure { app.notice = AppNotice(it.message ?: "서버에 보내지 못했어요. 인터넷 연결을 확인해 주세요.", BannerKind.ERROR) }
        app.working = null
    }
    // 에이전트가 모으고 돌아왔으면 버튼을 기다리지 않고 바로 정리한다
    LaunchedEffect(app.autoExtract) { if (app.autoExtract) { app.autoExtract = false; send() } }

    Screen(
        step = 2,
        onBack = { app.route = Route.METHOD },
        bottom = {
            if (m.items.isEmpty()) PrimaryButton("자료 모으러 가기") { app.route = Route.METHOD }
            else {
                PrimaryButton("분석 보내기 (${kept}개)", enabled = kept > 0, icon = R.drawable.ic_sparkle) { send() }
                Text(
                    "켜 둔 자료만 싹다정리 서버로 보내요.", style = MaterialTheme.typography.bodySmall, color = Brand.Text3,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        },
    ) {
        Title("모은 자료를\n확인해 주세요")
        if (m.items.isEmpty()) {
            EmptyState(R.drawable.illus_empty, "아직 모은 자료가 없어요", "채팅방이나 파일이나 사진으로 모아 주세요.")
            return@Screen
        }
        Lead("신고에 쓰지 않을 자료는 꺼 주세요. 눌러서 내용을 볼 수 있어요.")
        app.notice?.let { Banner(it.text, it.kind) { app.notice = null } }
        m.items.forEach { item ->
            ItemRow(app, m.caseId, item) { opened = item.id }
        }
    }

    opened?.let { id ->
        val item = m.items.firstOrNull { it.id == id } ?: return@let
        ModalBottomSheet(onDismissRequest = { opened = null }, containerColor = Brand.Surface) {
            ItemDetail(app, m.caseId, item)
        }
    }
}

@Composable
private fun ItemRow(app: AppState, caseId: String, item: EvidenceItem, onOpen: () -> Unit) {
    AppCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val first = item.images.firstOrNull { !it.captureBlocked }
            if (first != null) Thumb(app.store.file(caseId, first.file), 56.dp, 72.dp)
            else IconBadge(kindIcon(item), size = 56.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(kindLabel(item), style = MaterialTheme.typography.titleMedium, color = if (item.excluded) Brand.Text3 else Brand.Navy)
                Text(
                    if (item.excluded) "보내지 않아요" else itemDetail(item),
                    style = MaterialTheme.typography.bodyMedium, color = Brand.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = !item.excluded,
                onCheckedChange = { app.store.setExcluded(item.id, !it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Brand.Teal600),
            )
        }
    }
}

@Composable
private fun ItemDetail(app: AppState, caseId: String, item: EvidenceItem) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(kindLabel(item), style = MaterialTheme.typography.titleLarge, color = Brand.Navy)
        Text(itemDetail(item), style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
        if (item.images.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item.images.forEach { img ->
                    if (img.captureBlocked) Box(Modifier.size(120.dp, 210.dp).clip(RoundedCornerShape(12.dp)).background(Brand.Bg), contentAlignment = Alignment.Center) {
                        Text("화면 보호로\n캡처 안 됨", style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
                    } else Thumb(app.store.file(caseId, img.file), 120.dp, 210.dp)
                }
            }
        }
        item.chat?.let { chat ->
            HorizontalDivider(color = Brand.Line)
            chat.counterpart?.let { Text("상대: ${Masking.mask(it)}", style = MaterialTheme.typography.titleMedium, color = Brand.Navy) }
            chat.messages.take(40).forEach { msg -> ChatLine(msg.side, Masking.mask(msg.text), msg.timeLabel) }
            if (chat.messages.size > 40) Text("… ${chat.messages.size - 40}개 더", style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
        }
        item.file?.let { name ->
            val preview by produceState("", name) {
                value = withContext(Dispatchers.IO) { runCatching { app.store.file(caseId, name).useLines { it.take(20).joinToString("\n") } }.getOrDefault("") }
            }
            HorizontalDivider(color = Brand.Line)
            Text(Masking.mask(preview), style = MaterialTheme.typography.bodyMedium, color = Brand.Navy)
        }
        Text("계좌번호와 전화번호는 가려서 보여 드려요.", style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
    }
}

/** 말풍선 미리보기: 나는 오른쪽, 상대는 왼쪽 */
@Composable
private fun ChatLine(side: String, text: String, time: String?) {
    val me = side == "me"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (me) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (me && time != null) Text(time, style = MaterialTheme.typography.bodySmall, color = Brand.Text3, modifier = Modifier.padding(end = 6.dp))
        Text(
            text, style = MaterialTheme.typography.bodyMedium, color = if (me) androidx.compose.ui.graphics.Color.White else Brand.Navy,
            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(14.dp))
                .background(if (me) Brand.Teal600 else Brand.Bg).padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (!me && time != null) Text(time, style = MaterialTheme.typography.bodySmall, color = Brand.Text3, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun Thumb(file: File, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp) {
    val bmp by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outHeight / sample > 600) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
    }
    Box(Modifier.size(w, h).clip(RoundedCornerShape(10.dp)).background(Brand.Bg)) {
        bmp?.let { Image(it, contentDescription = "캡처 화면", Modifier.size(w, h), contentScale = ContentScale.Crop) }
    }
}

// ---------------- 3단계: 정리한 초안 확인 ----------------

private enum class Field(val label: String, val icon: Int, val keyboard: KeyboardType = KeyboardType.Text, val lines: Int = 1) {
    DESCRIPTION("피해 내용", R.drawable.ic_text, lines = 6),
    AMOUNT("보낸 돈", R.drawable.ic_money, KeyboardType.Number),
    DATE("보낸 날짜 (예: 2026-12-05)", R.drawable.ic_calendar),
    PLATFORM("거래한 곳", R.drawable.ic_store),
    COUNTERPART("상대방 (닉네임, 계좌, 연락처)", R.drawable.ic_person, lines = 3),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftScreen(app: AppState) {
    val case by app.store.current.collectAsState()
    val d = app.draft
    var editing by remember { mutableStateOf<Field?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) } // "chat" | "evidence"

    fun value(f: Field) = when (f) {
        Field.DESCRIPTION -> d.description
        Field.AMOUNT -> d.amount.takeIf { it.isNotBlank() }?.let { "${it}원" }.orEmpty()
        Field.DATE -> d.incidentDate
        Field.PLATFORM -> d.platform
        Field.COUNTERPART -> Masking.mask(d.counterparty)
    }

    fun analyze() = app.scope.launch {
        if (d.description.isBlank()) { editing = Field.DESCRIPTION; return@launch }
        if (!d.dateValid) { app.notice = AppNotice("날짜는 2026-12-05 처럼 적어 주세요.", BannerKind.WARN); editing = Field.DATE; return@launch }
        app.working = Working.ANALYZE
        app.notice = null
        runCatching { app.api.analyze(d.toJson()) }
            .onSuccess { app.analysis = it; app.route = Route.RESULT }
            .onFailure { app.notice = AppNotice(it.message ?: "분석하지 못했어요. 다시 시도해 주세요.", BannerKind.ERROR) }
        app.working = null
    }

    Screen(
        step = 3,
        onBack = { app.route = Route.REVIEW },
        bottom = { PrimaryButton("이대로 분석하기", icon = R.drawable.ic_sparkle) { analyze() } },
    ) {
        Title("이렇게\n정리했어요")
        Lead(if (app.extractionMode == "llm") "AI가 정리했어요. 틀린 곳만 눌러서 고쳐 주세요." else "자료에서 찾은 내용이에요. 빈 곳을 눌러 채워 주세요.")
        app.notice?.let { Banner(it.text, it.kind) { app.notice = null } }
        if (app.warnings.isNotEmpty()) {
            Banner(app.warnings.first() + if (app.warnings.size > 1) " (외 ${app.warnings.size - 1}개)" else "", BannerKind.WARN)
        }
        AppCard(onClick = { editing = Field.DESCRIPTION }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("피해 내용", style = MaterialTheme.typography.bodySmall, color = Brand.Text3, modifier = Modifier.weight(1f))
                Text("수정", style = MaterialTheme.typography.labelMedium, color = Brand.Teal600)
            }
            Text(
                Masking.mask(d.description).ifBlank { "비어 있어요. 눌러서 입력하세요" }, style = MaterialTheme.typography.bodyLarge,
                color = if (d.description.isBlank()) Brand.Warn else Brand.Navy, maxLines = 5, overflow = TextOverflow.Ellipsis,
            )
        }
        AppCard {
            listOf(Field.AMOUNT, Field.DATE, Field.PLATFORM, Field.COUNTERPART).forEachIndexed { i, f ->
                if (i > 0) HorizontalDivider(color = Brand.Line)
                SummaryRow(f.icon, f.label.substringBefore(" ("), value(f)) { editing = f }
            }
        }
        AppCard {
            SummaryLink(R.drawable.ic_chat, "대화 원문", "${d.chatHistory.lines().count { it.isNotBlank() }}줄") { sheet = "chat" }
            if (app.notes.isNotEmpty()) {
                HorizontalDivider(color = Brand.Line)
                SummaryLink(R.drawable.ic_shield, "증거로 쓸 자료", "${app.notes.size}개") { sheet = "evidence" }
            }
            HorizontalDivider(color = Brand.Line)
            SummaryLink(R.drawable.ic_person, "상대방 사기 이력 조회", lookupBadge(app)) { sheet = "lookup" }
        }
    }

    editing?.let { f ->
        val initial = when (f) {
            Field.DESCRIPTION -> d.description; Field.AMOUNT -> d.amount; Field.DATE -> d.incidentDate
            Field.PLATFORM -> d.platform; Field.COUNTERPART -> d.counterparty
        }
        EditDialog(f.label, initial, f.keyboard, f.lines, onDismiss = { editing = null }) { v ->
            app.draft = when (f) {
                Field.DESCRIPTION -> d.copy(description = v)
                Field.AMOUNT -> d.copy(amount = v.filter(Char::isDigit).toLongOrNull()?.let { "%,d".format(it) }.orEmpty())
                Field.DATE -> d.copy(incidentDate = v.trim())
                Field.PLATFORM -> d.copy(platform = v)
                Field.COUNTERPART -> d.copy(counterparty = v)
            }
            editing = null
        }
    }

    if (sheet == "lookup") { LookupSheet(app) { sheet = null }; return }
    sheet?.let { which ->
        val items = remember(case) { case?.items.orEmpty().associateBy { it.id } }
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Brand.Surface) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (which == "chat") {
                    Text("대화 원문", style = MaterialTheme.typography.titleLarge, color = Brand.Navy)
                    Text(Masking.mask(d.chatHistory), style = MaterialTheme.typography.bodyMedium, color = Brand.Navy)
                } else {
                    Text("증거로 쓸 자료", style = MaterialTheme.typography.titleLarge, color = Brand.Navy)
                    app.notes.forEach { n ->
                        InfoRow(R.drawable.ic_check, n.label + (items[n.itemId]?.let { " — ${kindLabel(it)}" } ?: ""))
                        Text(n.why, style = MaterialTheme.typography.bodyMedium, color = Brand.Text2, modifier = Modifier.padding(start = 52.dp))
                    }
                }
            }
        }
    }
}

private fun lookupBadge(app: AppState): String {
    val r = app.lookup ?: return "경찰청, 더치트"
    return when {
        r.anyFound -> "신고 있음"
        r.anyChecked -> "결과 없음"
        else -> "기록함"
    }
}

@Composable
private fun SummaryLink(icon: Int, label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = Brand.Navy, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
        Image(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp).padding(start = 4.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Brand.Text3))
    }
}

@Composable
private fun EditDialog(label: String, initial: String, keyboard: KeyboardType, lines: Int, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label.substringBefore(" (")) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text(label) },
                modifier = Modifier.fillMaxWidth(), minLines = lines, maxLines = maxOf(lines, 8),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            )
        },
        confirmButton = { TextButton({ onSave(text) }) { Text("저장") } },
        dismissButton = { TextButton(onDismiss) { Text("취소") } },
    )
}
