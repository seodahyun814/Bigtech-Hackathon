package com.reportfit.agent.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.reportfit.agent.BuildConfig
import com.reportfit.agent.R
import com.reportfit.agent.collect.AppProfile
import com.reportfit.agent.collect.Collection
import com.reportfit.agent.collect.CollectorService
import com.reportfit.agent.importer.Importer
import kotlinx.coroutines.launch

/** 가져오기를 실행하고 결과를 안내 띠로 보여 준다 */
@Composable
private fun rememberImport(app: AppState): (suspend (Importer) -> Importer.Outcome) -> Unit {
    val context = LocalContext.current
    val importer = remember { Importer(context, app.store) }
    return { block ->
        app.scope.launch {
            app.working = Working.IMPORT
            val outcome = runCatching { block(importer) }.getOrNull()
            app.working = null
            app.notice = when {
                outcome == null -> AppNotice("가져오지 못했어요. 다시 시도해 주세요.", BannerKind.ERROR)
                outcome.added > 0 -> AppNotice(outcome.message, BannerKind.OK)
                else -> AppNotice(outcome.message, BannerKind.WARN)
            }
            app.route = Route.METHOD
        }
    }
}

// ---------------- 1단계: 어떻게 모을까요? ----------------

@Composable
fun MethodScreen(app: AppState) {
    val context = LocalContext.current
    val case by app.store.current.collectAsState()
    val collecting by Collection.state.collectAsState()
    val runImport = rememberImport(app)
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Importer.MAX_IMAGES)) { uris ->
        if (uris.isNotEmpty()) runImport { it.importImages(uris) }
    }
    val m = case
    if (m == null) { LaunchedEffect(Unit) { app.route = Route.HOME }; return }
    val count = m.items.count { !it.excluded }

    Screen(
        step = 1,
        onBack = { app.route = Route.HOME },
        bottom = {
            PrimaryButton(if (count > 0) "모은 자료 확인하기 (${count}개)" else "자료를 모으면 다음으로 갈 수 있어요", enabled = count > 0) {
                app.notice = null
                app.route = Route.REVIEW
            }
        },
    ) {
        Title("증거를 어떻게\n모을까요?")
        Lead("편한 방법 하나만 골라도 돼요.")
        // 방금 일어난 일을 먼저 알려 준다
        when (val s = collecting) {
            is Collection.State.Done -> Banner("${s.reason} (메시지 ${s.messages}개)", BannerKind.OK) { com.reportfit.agent.collect.Collection.reset() }
            is Collection.State.Failed -> Banner(s.message, BannerKind.ERROR) { com.reportfit.agent.collect.Collection.reset() }
            else -> app.notice?.let { Banner(it.text, it.kind) { app.notice = null } }
        }
        ChoiceTile(R.drawable.illus_tile_chat, "채팅방에서 바로 모으기", "대화를 자동으로 넘기며 담아요", badge = "추천") {
            app.route = when {
                CollectorService.isEnabled(context) -> Route.CHAT_GUIDE
                app.consentGiven -> Route.CHAT_GUIDE
                else -> Route.CONSENT
            }
        }
        ChoiceTile(R.drawable.illus_tile_file, "카톡 대화 파일 올리기", "카톡 ‘대화 내보내기’로 만든 파일") {
            app.route = Route.KAKAO_GUIDE
        }
        ChoiceTile(R.drawable.illus_tile_photo, "사진이나 캡처 고르기", "입금 내역, 이미 찍어 둔 캡처") {
            pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}

// ---------------- 채팅방에서 모으기 안내 ----------------

@Composable
fun ChatGuideScreen(app: AppState) {
    val context = LocalContext.current
    val a11yOn = remember(app.resumeTick) { CollectorService.isEnabled(context) }
    val collecting by Collection.state.collectAsState()

    // 첫 화면의 [채팅 모으기 권한 켜기]로 왔으면, 켜진 걸 확인하는 즉시 첫 화면으로 돌려보낸다.
    // 말로 시작했는데 권한이 없어 여기로 왔다면, 켜지자마자 에이전트가 이어서 모은다
    if (a11yOn && app.pendingMission != null) {
        LaunchedEffect(Unit) { resumePendingAgent(app) }
    }
    if (a11yOn && app.collectReturn == Route.HOME) {
        LaunchedEffect(Unit) {
            app.notice = AppNotice("채팅 모으기 권한을 켰어요. 이제 사기 당했을 때 채팅방에서 바로 모을 수 있어요.", BannerKind.OK)
            app.collectReturn = null
            app.route = Route.HOME
        }
        return
    }

    if (!a11yOn) {
        var showTip by remember { mutableStateOf(false) }
        Screen(
            step = if (app.collectReturn == Route.HOME) null else 1, // 첫 화면에서 미리 켤 때는 단계 표시 없음
            onBack = { app.route = app.collectReturn ?: Route.METHOD },
            bottom = { PrimaryButton("설정 열기", icon = R.drawable.ic_settings) { openAccessibilitySettings(context) } },
        ) {
            Illustration(R.drawable.illus_settings, 170.dp)
            Title("‘증거 모으기’를\n켜 주세요")
            Lead("한 번만 켜 두면 돼요. 켜고 나서 뒤로 오면 이어서 안내할게요.")
            AppCard {
                StepRow(1, "설정에서 [설치된 앱] 누르기")
                StepRow(2, "[싹다정리 증거 모으기] 누르기")
                StepRow(3, "스위치를 켜고 [허용]")
            }
            Row(
                Modifier.fillMaxWidth().clickable { showTip = !showTip }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_warning), null, tint = Brand.Warn, modifier = Modifier.padding(end = 8.dp))
                Text("스위치가 회색으로 막혀 있나요?", style = MaterialTheme.typography.titleMedium, color = Brand.Warn, modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Brand.Warn)
            }
            AnimatedVisibility(showTip) {
                Banner("설정 › 앱 › 싹다정리 › 오른쪽 위 ⋮ › [제한된 설정 허용]을 누른 뒤 다시 켜 주세요.", BannerKind.WARN)
            }
        }
        return
    }

    val apps = buildList {
        addAll(AppProfile.REAL)
        if (BuildConfig.DEBUG) add(AppProfile.TESTCHAT)
    }.sortedByDescending { context.packageManager.getLaunchIntentForPackage(it.packageName) != null } // 설치된 앱을 위로
    Screen(
        step = 1,
        onBack = { app.route = app.collectReturn ?: Route.METHOD },
        bottom = {
            apps.forEachIndexed { i, p ->
                val launch = context.packageManager.getLaunchIntentForPackage(p.packageName)
                val label = if (launch != null) "${p.label} 열기" else "${p.label} (설치되지 않음)"
                val open = { context.startActivity(launch!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                if (i == 0 && launch != null) PrimaryButton(label, onClick = open)
                else SecondaryButton(label, enabled = launch != null, onClick = open)
            }
        },
    ) {
        Title("채팅방에서\n이렇게 모아요")
        when (val s = collecting) {
            is Collection.State.Running -> Banner("모으는 중… 화면 ${s.pages}장, 메시지 ${s.messages}개", BannerKind.INFO)
            is Collection.State.Done -> Banner("${s.reason} (메시지 ${s.messages}개)", BannerKind.OK)
            else -> Unit
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepRow(1, "사기 대화방 열기", "아래 버튼으로 앱을 열고 그 채팅방에 들어가요", R.drawable.illus_step_open)
            StepRow(2, "[여기서부터 모으기]", "화면 오른쪽에 뜨는 버튼을 눌러요", R.drawable.illus_step_button)
            StepRow(3, "끝날 때까지 기다리기", "위로 넘기며 대화를 다 담으면 알려 드려요", R.drawable.illus_step_scroll)
        }
        if (apps.any { !it.hasChat && context.packageManager.getLaunchIntentForPackage(it.packageName) != null }) {
            Banner("KREAM은 판매자와 채팅이 없어요. MY › 구매 내역이나 그 거래 상세 화면을 열고 [이 화면만 담기]를 눌러 주세요.", BannerKind.INFO)
        }
    }
}

// ---------------- 카톡 대화 파일 안내 ----------------

@Composable
fun KakaoGuideScreen(app: AppState) {
    val runImport = rememberImport(app)
    val pickText = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runImport { it.importKakaoFile(uri) }
    }
    Screen(
        step = 1,
        onBack = { app.route = Route.METHOD },
        bottom = { PrimaryButton("대화 파일 고르기", icon = R.drawable.ic_file) { pickText.launch(arrayOf("text/plain")) } },
    ) {
        Illustration(R.drawable.illus_tile_file, 120.dp)
        Title("카톡 대화 파일\n올리기")
        Lead("카카오톡에서 대화를 파일로 내보낸 뒤 골라 주세요.")
        AppCard {
            StepRow(1, "채팅방 오른쪽 위 ≡ 누르기")
            StepRow(2, "아래 톱니(설정) › [대화 내용 내보내기]")
            StepRow(3, "[텍스트만 보내기] 고르기")
            StepRow(4, "파일로 저장한 뒤 아래 버튼으로 고르기")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(R.drawable.ic_share, size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Text("3번에서 [싹다정리]을 고르면 바로 담겨요.", style = MaterialTheme.typography.bodyMedium, color = Brand.Text2)
        }
    }
}
