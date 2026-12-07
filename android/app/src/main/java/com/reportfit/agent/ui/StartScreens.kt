package com.reportfit.agent.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.reportfit.agent.BuildConfig
import com.reportfit.agent.collect.AppProfile
import com.reportfit.agent.collect.Collection
import com.reportfit.agent.collect.CollectorService
import com.reportfit.agent.importer.Importer
import com.reportfit.agent.voice.IntentRules
import com.reportfit.agent.voice.VoiceTrigger
import kotlinx.coroutines.launch

// ---------------- 첫 화면: 말로 시작 ----------------

@Composable
fun HomeScreen(app: AppState) {
    val context = LocalContext.current
    val case by app.store.current.collectAsState()
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }
    var notFraud by remember { mutableStateOf(false) }
    var replaceWith by remember { mutableStateOf<PendingStart?>(null) }

    fun startNew(note: String?) {
        // 사건은 하나만 둔다. 새로 시작하면 이전 사건의 자료를 지워 폰에 남지 않게 한다.
        app.store.current.value?.caseId?.let(app.store::deleteCase)
        app.resetCase()
        app.store.start(note)
        app.route = if (app.consentGiven && CollectorService.isEnabled(context)) Route.GUIDE else Route.CONSENT
    }
    fun begin(note: String?) {
        if (app.store.current.value?.items?.isNotEmpty() == true) replaceWith = PendingStart(note) else startNew(note)
    }

    val voice = remember {
        VoiceTrigger(context, object : VoiceTrigger.Listener {
            override fun onPartial(text: String) { heard = text }
            override fun onFinal(text: String) {
                listening = false; heard = text
                if (IntentRules.isFraudReport(text)) begin(text) else notFraud = true
            }
            override fun onError(message: String) { listening = false; app.message = message }
        })
    }
    DisposableEffect(Unit) { onDispose { voice.stop() } }

    fun listen() {
        notFraud = false; heard = ""; app.message = null
        listening = true
        voice.start()
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else app.message = "마이크 권한이 없어도 [글자로 시작하기]로 쓸 수 있어요."
    }
    fun onMic() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    // 빠른 설정 타일·바로가기로 들어오면 바로 듣기 시작한다.
    LaunchedEffect(app.autoVoice) { if (app.autoVoice) { app.autoVoice = false; onMic() } }

    ScreenScaffold(
        title = "리포트핏",
        subtitle = "중고거래 사기를 당했다면, 말로 시작하세요. 채팅 증거를 모아 신고 자료로 정리해 드려요.",
    ) {
        PrimaryButton(if (listening) "듣고 있어요… 말씀하세요" else "🎤 말로 시작하기", Modifier.fillMaxWidth().heightIn(min = 72.dp), enabled = !listening && voice.isAvailable) { onMic() }
        if (!voice.isAvailable) Notice("이 기기에서는 음성 인식을 쓸 수 없어요. 글자로 시작해 주세요.")
        if (heard.isNotBlank()) Text("“$heard”", style = MaterialTheme.typography.titleMedium)
        if (notFraud) {
            Notice("사기 피해 신고를 도와드리는 앱이에요. “중고거래 사기 당했어”처럼 말해 보세요.")
            SecondaryButton("그래도 이 말로 시작하기", Modifier.fillMaxWidth()) { begin(heard) }
        }
        SecondaryButton("글자로 시작하기", Modifier.fillMaxWidth()) { begin(null) }
        case?.let { c ->
            SectionCard("진행 중인 사건") {
                Text("모은 자료 ${c.items.size}개 · ${c.createdAt.take(16).replace('T', ' ')}")
                c.voiceNote?.let { Notice("메모: $it") }
                PrimaryButton("이어서 하기", Modifier.fillMaxWidth()) { app.route = Route.GUIDE }
            }
        }
        app.message?.let { Notice(it, isError = true) }
        Notice("서버: ${BuildConfig.API_BASE_URL}")
    }

    replaceWith?.let { pending ->
        AlertDialog(
            onDismissRequest = { replaceWith = null },
            title = { Text("새 사건으로 시작할까요?") },
            text = { Text("진행 중인 사건의 자료 ${case?.items?.size ?: 0}개가 이 폰에서 지워지고 되돌릴 수 없어요. 필요하면 [이어서 하기]에서 먼저 증거 묶음을 저장하세요.") },
            confirmButton = { TextButton({ replaceWith = null; startNew(pending.note) }) { Text("지우고 새로 시작") } },
            dismissButton = { TextButton({ replaceWith = null }) { Text("취소") } },
        )
    }
}

private data class PendingStart(val note: String?)

// ---------------- 접근성 고지·동의 (다른 고지와 합치지 않는 별도 화면) ----------------

@Composable
fun ConsentScreen(app: AppState) {
    val context = LocalContext.current
    ScreenScaffold(
        title = "채팅 화면을 대신 모으려면 권한이 필요해요",
        bottom = {
            PrimaryButton("동의하고 설정 열기", Modifier.weight(1f)) {
                app.consentGiven = true
                app.route = Route.GUIDE
                openAccessibilitySettings(context)
            }
            PrimaryButton("동의 안 함 — 사진으로 직접 올릴게요", Modifier.weight(1f)) {
                app.consentGiven = false
                app.route = Route.GUIDE
            }
        },
    ) {
        Text("리포트핏은 접근성 서비스를 사용해, 회원님이 [여기서부터 모으기]를 누른 채팅방에서만 다음을 합니다.")
        listOf(
            "채팅방을 위로 넘기며 메시지 글자를 읽고 화면을 캡처합니다.",
            "대상 앱: 당근, 카카오톡. 다른 앱의 화면은 읽지 않습니다.",
            "모은 자료는 이 폰 안에만 저장되며, 회원님이 확인하고 [분석 보내기]를 눌렀을 때만 리포트핏 서버로 전송됩니다.",
            "서버는 신고 자료를 만들기 위해 내용을 AI(Anthropic Claude)로 분석하고, 분석이 끝나면 원본을 저장하지 않습니다.",
            "앱은 회원님 대신 메시지를 보내거나, 결제·송금 버튼을 누르지 않습니다.",
            "언제든 설정에서 권한을 끄고, 앱에서 모은 자료를 삭제할 수 있습니다.",
        ).forEach { Text("• $it") }
    }
}

// ---------------- 모으기 안내 ----------------

@Composable
fun GuideScreen(app: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val case by app.store.current.collectAsState()
    val collecting by Collection.state.collectAsState()
    val a11yOn = remember(app.resumeTick) { CollectorService.isEnabled(context) }
    val importer = remember { Importer(context, app.store) }
    var note by remember(case?.caseId) { mutableStateOf(case?.voiceNote.orEmpty()) }

    fun run(block: suspend () -> Importer.Outcome) = scope.launch {
        app.busy = "가져오는 중…"
        app.message = runCatching { block().message }.getOrElse { it.message ?: "가져오지 못했어요." }
        app.busy = null
    }
    val pickText = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) run { importer.importKakaoFile(uri) }
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Importer.MAX_IMAGES)) { uris ->
        if (uris.isNotEmpty()) run { importer.importImages(uris) }
    }

    if (case == null) { LaunchedEffect(Unit) { app.route = Route.HOME }; return }
    val items = case!!.items

    ScreenScaffold(
        title = "증거 모으기",
        subtitle = "채팅방에서 바로 모으거나, 대화 파일·사진을 직접 올려 주세요.",
        bottom = {
            SecondaryButton("처음으로", Modifier.weight(1f)) { app.route = Route.HOME }
            PrimaryButton("모은 자료 확인 (${items.size})", Modifier.weight(1.4f), enabled = items.isNotEmpty()) { app.route = Route.REVIEW }
        },
    ) {
        SectionCard("1. 채팅방에서 모으기") {
            if (!a11yOn) {
                Notice(if (app.consentGiven) "접근성 설정에서 [리포트핏 증거 모으기]를 켜 주세요." else "채팅방에서 바로 모으려면 접근성 권한 동의가 필요해요.")
                Notice("설정이 회색으로 막혀 있으면: 설정 › 앱 › 리포트핏 › ⋮ › [제한된 설정 허용] 후 다시 켜 주세요.")
                PrimaryButton(if (app.consentGiven) "접근성 설정 열기" else "권한 안내 보기", Modifier.fillMaxWidth()) {
                    if (app.consentGiven) openAccessibilitySettings(context) else app.route = Route.CONSENT
                }
            } else {
                Text("채팅방을 열고 가장 최근 메시지가 보이는 곳에서 오른쪽의 [여기서부터 모으기]를 누르세요. 위로 넘기며 대화를 모아요.")
                val apps = buildList {
                    add(AppProfile.DAANGN); add(AppProfile.KAKAO)
                    if (BuildConfig.DEBUG) add(AppProfile.TESTCHAT)
                }
                apps.forEach { p ->
                    val launch = context.packageManager.getLaunchIntentForPackage(p.packageName)
                    SecondaryButton(if (launch != null) "${p.label} 열기" else "${p.label} (설치되지 않음)", Modifier.fillMaxWidth(), enabled = launch != null) {
                        context.startActivity(launch!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            when (val s = collecting) {
                is Collection.State.Running -> Busy("모으는 중… 화면 ${s.pages}장 · 메시지 ${s.messages}개")
                is Collection.State.Done -> Notice("${s.reason} (화면 ${s.pages}장 · 메시지 ${s.messages}개)")
                is Collection.State.Failed -> Notice(s.message, isError = true)
                Collection.State.Idle -> Unit
            }
        }

        SectionCard("2. 직접 올리기") {
            Notice("카카오톡: 채팅방 ≡ › 설정(톱니) › 대화 내용 내보내기 › [텍스트만 보내기] › 리포트핏 선택")
            SecondaryButton("카카오톡 대화 파일(txt) 고르기", Modifier.fillMaxWidth()) { pickText.launch(arrayOf("text/plain")) }
            SecondaryButton("사진 고르기 (캡처·입금 내역)", Modifier.fillMaxWidth()) {
                pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }

        SectionCard("사건 메모") {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it; app.store.setVoiceNote(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("예) 당근에서 아이패드 사려고 45만원 보냈는데 연락이 끊겼어요") },
                minLines = 2,
            )
        }

        SectionCard("모은 자료 ${items.size}개") {
            if (items.isEmpty()) Notice("아직 모은 자료가 없어요.")
            items.forEach { Text("• ${itemTitle(it)}", fontWeight = if (it.excluded) FontWeight.Light else FontWeight.Normal) }
        }
        app.busy?.let { Busy(it) }
        app.message?.let { Notice(it) }
    }
}

fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
