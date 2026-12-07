package com.reportfit.agent.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.reportfit.agent.BuildConfig
import com.reportfit.agent.R
import com.reportfit.agent.voice.IntentRules
import com.reportfit.agent.voice.VoiceTrigger

// ---------------- 첫 화면: 말 한마디로 시작 ----------------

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
        app.route = Route.METHOD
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
            override fun onError(message: String) { listening = false; app.notice = AppNotice(message, BannerKind.WARN) }
        })
    }
    DisposableEffect(Unit) { onDispose { voice.stop() } }

    fun listen() {
        notFraud = false; heard = ""; app.notice = null
        listening = true
        voice.start()
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else app.notice = AppNotice("마이크 권한이 없어도 아래 [버튼으로 시작하기]로 쓸 수 있어요.", BannerKind.WARN)
    }
    fun onMic() {
        if (listening) { voice.stop(); listening = false; return }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    // 빠른 설정 타일·바로가기로 들어오면 바로 듣기 시작한다.
    LaunchedEffect(app.autoVoice) { if (app.autoVoice) { app.autoVoice = false; onMic() } }

    Screen(
        bottom = {
            val c = case
            if (c != null) {
                AppCard(onClick = { app.route = Route.METHOD }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(R.drawable.ic_file)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("하던 일 이어서 하기", style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
                            Text("모은 자료 ${c.items.size}개", style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
                        }
                        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Brand.Text3)
                    }
                }
            }
            LinkButton("말 대신 버튼으로 시작하기") { begin(null) }
        },
    ) {
        Spacer(Modifier.height(8.dp))
        Illustration(R.drawable.illus_hero, 190.dp)
        Title("사기 피해,\n말 한마디로 정리해요", center = true)
        Lead("채팅 속 증거를 대신 모아 신고 자료로 만들어 드려요.", center = true)
        Spacer(Modifier.height(4.dp))
        MicButton(listening = listening, enabled = voice.isAvailable) { onMic() }
        Text(
            when {
                listening && heard.isNotBlank() -> "“$heard”"
                listening -> "듣고 있어요. 편하게 말씀하세요"
                else -> "버튼을 누르고 “중고거래 사기 당했어”처럼 말해 보세요"
            },
            style = if (listening && heard.isNotBlank()) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (listening) Brand.Teal600 else Brand.Text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        if (notFraud) {
            Banner("“$heard” 라고 들었어요. 사기 피해 신고를 도와드리는 앱이에요.", BannerKind.INFO)
            SecondaryButton("이 말로 시작하기") { begin(heard) }
        }
        if (!voice.isAvailable) Banner("이 기기에서는 음성 인식을 쓸 수 없어요. 아래 버튼으로 시작해 주세요.", BannerKind.WARN)
        app.notice?.let { Banner(it.text, it.kind) { app.notice = null } }
        if (BuildConfig.DEBUG) Text("개발 서버 ${BuildConfig.API_BASE_URL}", style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
    }

    replaceWith?.let { pending ->
        AlertDialog(
            onDismissRequest = { replaceWith = null },
            title = { Text("새로 시작할까요?") },
            text = { Text("지금까지 모은 자료 ${case?.items?.size ?: 0}개가 이 폰에서 지워지고 되돌릴 수 없어요.") },
            confirmButton = { TextButton({ replaceWith = null; startNew(pending.note) }) { Text("지우고 새로 시작") } },
            dismissButton = { TextButton({ replaceWith = null; app.route = Route.METHOD }) { Text("이어서 하기") } },
        )
    }
}

private data class PendingStart(val note: String?)

// ---------------- 접근성 고지·동의 (정책상 다른 안내와 합치지 않는 별도 화면) ----------------

@Composable
fun ConsentScreen(app: AppState) {
    val context = LocalContext.current
    Screen(
        onBack = { app.route = Route.METHOD },
        bottom = {
            // 두 버튼은 같은 크기. 거절해도 파일·사진 경로로 계속 쓸 수 있다.
            PrimaryButton("동의하고 설정 열기") {
                app.consentGiven = true
                app.route = Route.CHAT_GUIDE
                openAccessibilitySettings(context)
            }
            SecondaryButton("동의 안 함 · 파일이나 사진으로 올릴게요") {
                app.consentGiven = false
                app.route = Route.METHOD
            }
        },
    ) {
        Illustration(R.drawable.illus_consent, 150.dp)
        Title("채팅을 대신 모으려면\n권한이 필요해요")
        Lead("리포트핏은 접근성 서비스를 이렇게만 써요.")
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            InfoRow(R.drawable.ic_eye, "회원님이 [여기서부터 모으기]를 누른 채팅방에서만 글자를 읽고 화면을 캡처해요.")
            InfoRow(R.drawable.ic_chat, "대상 앱은 당근·카카오톡뿐이에요. 다른 앱 화면은 읽지 않아요.")
            InfoRow(R.drawable.ic_device, "모은 자료는 이 폰에만 저장되고, [분석 보내기]를 눌렀을 때만 리포트핏 서버로 보내요.")
            InfoRow(R.drawable.ic_sparkle, "서버는 신고 자료를 만들려고 AI(Anthropic Claude)로 분석하고, 끝나면 원본을 저장하지 않아요.")
            InfoRow(R.drawable.ic_no_send, "회원님 대신 메시지를 보내거나 결제·송금 버튼을 누르지 않아요.")
            InfoRow(R.drawable.ic_trash, "권한은 설정에서 언제든 끄고, 모은 자료는 앱에서 언제든 지울 수 있어요.")
        }
    }
}

fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
