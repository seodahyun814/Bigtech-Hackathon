package com.reportfit.agent.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.reportfit.agent.store.EvidenceItem
import com.reportfit.agent.store.Masking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun itemTitle(item: EvidenceItem): String {
    val kind = when (item.kind) {
        EvidenceItem.CHAT_SCROLL -> "채팅 캡처"
        EvidenceItem.SINGLE_SCREEN -> "화면 한 장"
        EvidenceItem.GALLERY_IMAGE -> "사진"
        EvidenceItem.KAKAO_EXPORT -> "카카오톡 대화 파일"
        else -> item.kind
    }
    val count = when {
        item.chat != null && item.chat.messages.isNotEmpty() -> " · 메시지 ${item.chat.messages.size}개"
        item.images.isNotEmpty() -> " · ${item.images.size}장"
        else -> ""
    }
    return listOfNotNull(item.sourceLabel, kind).joinToString(" ") + count + if (item.excluded) " (제외)" else ""
}

// ---------------- 모은 자료 확인: 뺄 것 고르기 ----------------

@Composable
fun ReviewScreen(app: AppState) {
    val scope = rememberCoroutineScope()
    val case by app.store.current.collectAsState()
    val m = case ?: return
    val kept = m.items.count { !it.excluded }

    fun send() = scope.launch {
        app.busy = "자료를 정리하는 중이에요… (최대 1분)"
        app.message = null
        runCatching { app.api.extract(m) { name -> app.store.file(m.caseId, name) } }
            .onSuccess { app.applyExtract(it); app.route = Route.DRAFT }
            .onFailure { app.message = it.message ?: "서버에 보내지 못했어요." }
        app.busy = null
    }

    ScreenScaffold(
        title = "모은 자료 확인",
        subtitle = "신고에 쓰지 않을 자료는 끄세요. 켜 둔 자료만 [분석 보내기]를 누를 때 서버로 보냅니다. 계좌·전화번호는 여기서 가려서 보여요.",
        bottom = {
            SecondaryButton("더 모으기", Modifier.weight(1f), enabled = app.busy == null) { app.route = Route.GUIDE }
            PrimaryButton("분석 보내기 ($kept)", Modifier.weight(1.4f), enabled = kept > 0 && app.busy == null) { send() }
        },
    ) {
        m.items.forEach { item -> ItemCard(app, m.caseId, item) }
        if (m.items.isEmpty()) Notice("모은 자료가 없어요.")
        app.busy?.let { Busy(it) }
        app.message?.let { Notice(it, isError = true) }
    }
}

@Composable
private fun ItemCard(app: AppState, caseId: String, item: EvidenceItem) {
    SectionCard(itemTitle(item)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("신고 자료에 넣기", Modifier.weight(1f))
            Switch(checked = !item.excluded, onCheckedChange = { app.store.setExcluded(item.id, !it) })
        }
        item.capturedAt?.let { Notice(it.take(16).replace('T', ' ')) }
        if (item.images.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item.images.forEach { img ->
                    if (img.captureBlocked) Box(Modifier.size(90.dp, 160.dp), contentAlignment = Alignment.Center) { Notice("화면 보호로\n캡처 안 됨") }
                    else Thumb(app.store.file(caseId, img.file))
                }
            }
        }
        item.chat?.let { chat ->
            chat.counterpart?.let { Notice("상대: ${Masking.mask(it)}" + (chat.title?.let { t -> " · $t" } ?: "")) }
            val msgs = chat.messages
            val shown = if (msgs.size > 8) msgs.take(4) + msgs.takeLast(4) else msgs
            shown.forEachIndexed { i, msg ->
                if (msgs.size > 8 && i == 4) Notice("… ${msgs.size - 8}개 더 …")
                val who = when (msg.side) { "me" -> "나"; "other" -> "상대"; else -> "·" }
                Text("$who: ${Masking.mask(msg.text)}", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (item.chat == null && item.screenText.isNotEmpty()) {
            Text(Masking.mask(item.screenText.take(8).joinToString("\n")), style = MaterialTheme.typography.bodySmall)
        }
        item.file?.let { name ->
            val preview by produceState("", name) {
                value = withContext(Dispatchers.IO) { runCatching { app.store.file(caseId, name).useLines { it.take(8).joinToString("\n") } }.getOrDefault("") }
            }
            Text(Masking.mask(preview), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Thumb(file: File) {
    val bmp by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outHeight / sample > 480) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
    }
    Box(Modifier.size(90.dp, 160.dp)) {
        bmp?.let { Image(it, contentDescription = "캡처 화면", Modifier.size(90.dp, 160.dp), contentScale = ContentScale.Crop) }
    }
}

// ---------------- 신고 초안 확인·수정 ----------------

@Composable
fun DraftScreen(app: AppState) {
    val scope = rememberCoroutineScope()
    val case by app.store.current.collectAsState()
    val d = app.draft
    val items = remember(case) { case?.items.orEmpty().associateBy { it.id } }

    fun analyze() = scope.launch {
        if (d.description.isBlank()) { app.message = "피해 내용을 적어 주세요."; return@launch }
        if (!d.dateValid) { app.message = "거래일은 2026-12-05 처럼 적어 주세요."; return@launch }
        app.busy = "신고 자료를 만드는 중이에요… (최대 1분)"
        app.message = null
        runCatching { app.api.analyze(d.toJson()) }
            .onSuccess { app.analysis = it; app.route = Route.RESULT }
            .onFailure { app.message = it.message ?: "분석하지 못했어요." }
        app.busy = null
    }

    ScreenScaffold(
        title = "신고 초안 확인",
        subtitle = if (app.extractionMode == "llm") "AI가 모은 자료로 정리한 초안이에요. 틀린 곳은 직접 고쳐 주세요."
        else "자료에서 규칙으로 찾은 내용이에요. 빈 곳을 채우고 틀린 곳을 고쳐 주세요.",
        bottom = {
            SecondaryButton("자료로 돌아가기", Modifier.weight(1f), enabled = app.busy == null) { app.route = Route.REVIEW }
            PrimaryButton("분석하기", Modifier.weight(1.4f), enabled = app.busy == null) { analyze() }
        },
    ) {
        if (app.warnings.isNotEmpty()) SectionCard("확인해 주세요") { app.warnings.forEach { Notice("• $it", isError = true) } }
        Field("피해 내용", d.description, minLines = 4) { app.draft = d.copy(description = it) }
        Field("거래 금액(원)", d.amount, keyboard = KeyboardType.Number) { v ->
            app.draft = d.copy(amount = v.filter(Char::isDigit).toLongOrNull()?.let { "%,d".format(it) }.orEmpty())
        }
        Field("거래일 (YYYY-MM-DD)", d.incidentDate) { app.draft = d.copy(incidentDate = it) }
        Field("거래 플랫폼", d.platform) { app.draft = d.copy(platform = it) }
        Field("상대방 정보 (닉네임·계좌·연락처)", d.counterparty, minLines = 2) { app.draft = d.copy(counterparty = it) }
        SectionCard("대화 원문 (${d.chatHistory.lines().count { it.isNotBlank() }}줄)") {
            Text(Masking.mask(d.chatHistory.lines().take(12).joinToString("\n")), style = MaterialTheme.typography.bodySmall)
        }
        if (app.notes.isNotEmpty()) SectionCard("증거로 쓸 자료") {
            app.notes.forEach { n ->
                Text("• ${n.label}" + (items[n.itemId]?.let { " — ${itemTitle(it)}" } ?: ""))
                Notice("   ${n.why}")
            }
        }
        app.busy?.let { Busy(it) }
        app.message?.let { Notice(it, isError = true) }
    }
}

@Composable
private fun Field(label: String, value: String, minLines: Int = 1, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}
