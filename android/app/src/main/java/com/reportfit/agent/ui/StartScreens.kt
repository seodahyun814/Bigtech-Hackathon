package com.reportfit.agent.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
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
import com.reportfit.agent.collect.AgentTarget
import com.reportfit.agent.collect.AppProfile
import com.reportfit.agent.collect.CollectorService
import androidx.compose.foundation.layout.size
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
    var typing by remember { mutableStateOf(false) }

    fun startNew(note: String?) {
        // 사건은 하나만 둔다. 새로 시작하면 이전 사건의 자료를 지워 폰에 남지 않게 한다.
        app.store.current.value?.caseId?.let(app.store::deleteCase)
        app.resetCase()
        app.store.start(note)
        // 말에서 앱·상대를 알 수 있으면 에이전트가 바로 찾아 모은다. 모르면 모으는 방법을 고르게 한다.
        val target = note?.let { AgentTarget.from(context, it) }
        if (target != null) launchAgent(app, target) else app.route = Route.METHOD
    }
    fun begin(note: String?) {
        app.collectReturn = null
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
        if (ok) listen() else app.notice = AppNotice("마이크 권한이 없어도 아래 [글로 적어서 시작하기]로 쓸 수 있어요.", BannerKind.WARN)
    }
    fun onMic() {
        if (listening) { voice.stop(); listening = false; return }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    // 첫 화면에서 권한 설정을 하고 돌아왔으면 돌아올 곳 표시를 지운다(이후 수집은 평소처럼 방법 고르기로).
    LaunchedEffect(Unit) { if (app.collectReturn == Route.HOME) app.collectReturn = null }
    val collectorOn = remember(app.resumeTick) { CollectorService.isEnabled(context) }
    fun setupCollector() {
        // 정책상 동의 화면을 먼저 보여 준다. 이미 동의했으면 켜는 방법 안내로 바로 간다. 켜지면 첫 화면으로 돌아온다.
        app.collectReturn = Route.HOME
        app.route = if (app.consentGiven) Route.CHAT_GUIDE else Route.CONSENT
    }
    // 빠른 설정 타일·바로가기로 들어오면 바로 듣기 시작한다.
    LaunchedEffect(app.autoVoice) { if (app.autoVoice) { app.autoVoice = false; onMic() } }
    LaunchedEffect(app.autoSay) { app.autoSay?.let { app.autoSay = null; heard = it; app.collectReturn = null; startNew(it) } }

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
            SecondaryButton("글로 적어서 시작하기", icon = R.drawable.ic_chat) { typing = true; notFraud = false }
            LinkButton("말 없이 버튼으로 시작하기") { begin(null) }
        },
    ) {
        Spacer(Modifier.height(8.dp))
        Illustration(R.drawable.illus_hero, if (collectorOn) 190.dp else 140.dp)
        Title("사기 피해,\n말 한마디로 정리해요", center = true)
        Lead("채팅 속 증거를 대신 모아 신고 자료로 만들어 드려요.", center = true)
        Spacer(Modifier.height(4.dp))
        MicButton(listening = listening, enabled = voice.isAvailable) { onMic() }
        Text(
            when {
                listening && heard.isNotBlank() -> "“$heard”"
                listening -> "듣고 있어요. 편하게 말씀하세요"
                else -> "버튼을 누르고 “중고거래 사기 당했어요”처럼 말하거나 아래에 글로 적어 보세요"
            },
            style = if (listening && heard.isNotBlank()) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (listening) Brand.Teal600 else Brand.Text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        if (collectorOn) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check), null, tint = Brand.Ok, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("채팅 모으기 권한이 켜져 있어요", style = MaterialTheme.typography.bodyMedium, color = Brand.Ok)
            }
        } else {
            AppCard(onClick = ::setupCollector) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(R.drawable.ic_settings, bg = Brand.WarnBg, tint = Brand.Warn)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("채팅 모으기 권한 켜기", style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
                        Text("한 번만 켜 두면 채팅방에서 바로 증거를 모아요.", style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Brand.Text3)
                }
            }
        }
        // 말·글 없이 앱만 골라 바로 시작하는 버튼. 에이전트가 그 앱에서 피해가 의심되는 대화(KREAM은 구매 내역)를 찾는다.
        val targets = installedTargetApps()
        if (targets.isNotEmpty()) {
            Text("거래한 앱을 눌러 바로 모으기", style = MaterialTheme.typography.titleMedium, color = Brand.Navy, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            AppChips(targets) { p -> begin("${p.label}에서 사기 당했어요") }
        }
        if (notFraud) {
            Banner("“$heard” 라고 들었어요. 사기 피해 신고를 도와드리는 앱이에요.", BannerKind.INFO)
            SecondaryButton("이 말로 시작하기") { begin(heard) }
        }
        if (!voice.isAvailable) Banner("이 기기에서는 음성 인식을 쓸 수 없어요. 아래 [글로 적어서 시작하기]를 써 주세요.", BannerKind.WARN)
        app.notice?.let { Banner(it.text, it.kind) { app.notice = null } }
    }

    if (typing) TypeStartSheet(onDismiss = { typing = false }) { t -> typing = false; heard = t; begin(t) }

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

/** 이 폰에 깔려 있는 대상 앱. 디버그 빌드는 시연용 동네마켓을 맨 앞에 둔다. */
@Composable
fun installedTargetApps(): List<AppProfile> {
    val context = LocalContext.current
    return remember {
        buildList { if (BuildConfig.DEBUG) add(AppProfile.TESTCHAT); addAll(AppProfile.REAL) }
            .filter { context.packageManager.getLaunchIntentForPackage(it.packageName) != null }
    }
}

/** 앱 고르기 칩 한 줄. [selected] 가 있으면 그 칩을 진하게 보여 준다. */
@Composable
fun AppChips(apps: List<AppProfile>, selected: AppProfile? = null, onPick: (AppProfile) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        apps.forEach { p ->
            Box(Modifier.clip(RoundedCornerShape(50)).clickable { onPick(p) }) {
                if (p == selected) Pill(p.label, bg = Brand.Teal600, fg = Brand.Surface) else Pill(p.label)
            }
        }
    }
}

/** 말하기 어려운 곳(지하철·사무실)에서 쓰는 글자 입력. 음성과 같은 규칙(IntentRules)으로 사기 신고인지 판단한다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeStartSheet(onDismiss: () -> Unit, onStart: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var unsure by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<AppProfile?>(null) }
    val targets = installedTargetApps()
    val examples = listOf("중고거래 사기 당했어요", "돈 보냈는데 연락이 안 돼요", "물건 안 보내고 잠수탔어요")
    // 고른 앱이 있고 글에 앱 이름이 없으면 앞에 붙여 에이전트가 그 앱으로 가게 한다
    fun withApp(t: String): String {
        val p = picked ?: return t
        return if (AgentTarget.namedApp(t, BuildConfig.DEBUG) != null) t else "${p.label}에서 $t"
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Surface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("어떤 일이 있었나요?", style = MaterialTheme.typography.titleLarge, color = Brand.Navy)
            Text("한 줄이면 충분해요. 자세한 내용은 자료를 모은 뒤 AI가 정리해요.", style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
            OutlinedTextField(
                value = text, onValueChange = { text = it; unsure = false },
                placeholder = { Text("예: 중고거래 사기 당했어요") },
                modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                examples.forEach { ex ->
                    Box(Modifier.clip(RoundedCornerShape(50)).clickable { text = ex; unsure = false }) { Pill(ex) }
                }
            }
            if (targets.isNotEmpty()) {
                Text("어디서 거래했나요?", style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
                AppChips(targets, picked) { p -> picked = if (picked == p) null else p }
            }
            if (unsure) {
                Banner("사기 피해 이야기인지 알기 어려워요. 그래도 이 내용으로 시작할 수 있어요.", BannerKind.INFO)
                SecondaryButton("이 내용으로 시작하기") { onStart(withApp(text.trim())) }
            } else {
                PrimaryButton("시작하기", enabled = text.isNotBlank()) {
                    if (IntentRules.isFraudReport(text)) onStart(withApp(text.trim())) else unsure = true
                }
            }
        }
    }
}

// ---------------- 접근성 고지·동의 (정책상 다른 안내와 합치지 않는 별도 화면) ----------------

@Composable
fun ConsentScreen(app: AppState) {
    val context = LocalContext.current
    Screen(
        onBack = { app.route = app.collectReturn ?: Route.METHOD },
        bottom = {
            // 두 버튼은 같은 크기. 거절해도 파일·사진 경로로 계속 쓸 수 있다.
            // 권한이 이미 켜져 있고 말로 시작한 일이 있으면 설정을 거치지 않고 바로 에이전트가 시작한다
            val pending = app.pendingMission
            val ready = pending != null && CollectorService.instance != null
            PrimaryButton(if (ready) "동의하고 시작하기" else "동의하고 설정 열기") {
                app.consentGiven = true
                if (ready) launchAgent(app, pending!!) else { app.route = Route.CHAT_GUIDE; openAccessibilitySettings(context) }
            }
            SecondaryButton("동의 안 함 (파일이나 사진으로 올릴게요)") {
                app.consentGiven = false
                app.pendingMission = null
                app.route = app.collectReturn ?: Route.METHOD
            }
        },
    ) {
        Illustration(R.drawable.illus_consent, 150.dp)
        Title("채팅을 대신 모으려면\n권한이 필요해요")
        Lead("싹다정리는 접근성 서비스를 이렇게만 써요.")
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            InfoRow(R.drawable.ic_eye, "회원님이 사기 피해를 말한 뒤에만, 그 상대와의 채팅방, 거래 게시글, 상대 프로필의 글자를 읽고 화면을 캡처해요.")
            InfoRow(R.drawable.ic_chat, "대상 앱은 당근, 번개장터, KREAM, 카카오톡뿐이에요. 채팅방을 찾을 때 목록을 훑어보지만 다른 대화방은 열지 않아요. KREAM은 채팅이 없어 구매 내역만 담아요.")
            InfoRow(R.drawable.ic_device, "모은 자료는 이 폰에 저장하고, 다 모으면 정리를 위해 싹다정리 서버로 보내요.")
            InfoRow(R.drawable.ic_sparkle, "서버는 신고 자료를 만들려고 AI(Anthropic Claude)로 분석하고, 끝나면 원본을 저장하지 않아요.")
            InfoRow(R.drawable.ic_no_send, "채팅방, 게시글, 프로필을 여는 것만 해요. 메시지를 보내거나 결제, 송금 버튼은 누르지 않아요.")
            InfoRow(R.drawable.ic_trash, "모으는 중에도 화면 오른쪽 [멈추기]로 멈출 수 있고, 권한과 모은 자료는 언제든 끄고 지울 수 있어요.")
        }
    }
}

fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
