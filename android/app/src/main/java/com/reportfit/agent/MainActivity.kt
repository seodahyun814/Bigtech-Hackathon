package com.reportfit.agent

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.reportfit.agent.importer.Importer
import com.reportfit.agent.ui.AppNotice
import com.reportfit.agent.ui.AppState
import com.reportfit.agent.ui.BannerKind
import com.reportfit.agent.ui.BusyScreen
import com.reportfit.agent.ui.ChatGuideScreen
import com.reportfit.agent.ui.ConsentScreen
import com.reportfit.agent.ui.DraftScreen
import com.reportfit.agent.ui.HomeScreen
import com.reportfit.agent.ui.KakaoGuideScreen
import com.reportfit.agent.ui.MethodScreen
import com.reportfit.agent.ui.NextStepsScreen
import com.reportfit.agent.ui.ReportScreen
import com.reportfit.agent.ui.Working
import com.reportfit.agent.ui.ReportFitTheme
import com.reportfit.agent.ui.ResultScreen
import com.reportfit.agent.ui.ReviewScreen
import com.reportfit.agent.ui.Route
import kotlinx.coroutines.launch

/**
 * 화면 흐름(docs/android/06-ux-design.md): 첫 화면(음성) → 1 모으기(방법 고르기 · 채팅방/카톡 파일 안내, 처음엔 접근성 고지)
 * → 2 자료 확인 → 3 초안 확인 → 4 결과(웹뷰). 한 화면에는 한 가지 일만 둔다.
 * 들어오는 길: 런처 / 빠른 설정 타일·바로가기(바로 음성) / 다른 앱의 [공유](카카오톡 대화·사진) / 수집 오버레이의 [돌아가기].
 */
class MainActivity : ComponentActivity() {
    private val app by lazy { AppState.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent { ReportFitTheme { Surface(Modifier.fillMaxSize()) { AppRoot(app) } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        app.resumeTick++
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        when {
            intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE -> lifecycleScope.launch {
                app.working = Working.IMPORT
                val outcome = runCatching { Importer(this@MainActivity, app.store).importShare(intent) }.getOrNull()
                app.working = null
                app.notice = when {
                    outcome == null -> AppNotice("담을 수 있는 자료가 아니에요.", BannerKind.WARN)
                    outcome.added > 0 -> AppNotice(outcome.message, BannerKind.OK)
                    else -> AppNotice(outcome.message, BannerKind.WARN)
                }
                app.route = app.collectReturn ?: Route.METHOD
            }
            BuildConfig.DEBUG && intent.getStringExtra(EXTRA_SAY) != null -> { app.route = Route.HOME; app.autoSay = intent.getStringExtra(EXTRA_SAY) }
            intent.getStringExtra(EXTRA_ROUTE) == ROUTE_VOICE ->{ app.route = Route.HOME; app.autoVoice = true }
            intent.getStringExtra(EXTRA_ROUTE) == ROUTE_GUIDE && app.store.current.value != null -> app.route = app.collectReturn ?: Route.METHOD
            // 에이전트가 다 모으고 돌아왔다 → 자료 확인 화면에서 바로 AI 정리를 시작한다
            intent.getStringExtra(EXTRA_ROUTE) == ROUTE_AGENT_DONE && app.store.current.value != null -> { app.route = Route.REVIEW; app.autoExtract = true }
        }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        /** 디버그 빌드 전용 기기 테스트 입구: am start --es say "번개장터에서 ○○한테 사기당했어요" */
        const val EXTRA_SAY = "say"
        const val ROUTE_VOICE = "voice"
        const val ROUTE_GUIDE = "guide"
        const val ROUTE_AGENT_DONE = "agent_done"
    }
}

@Composable
private fun AppRoot(app: AppState) {
    // 오래 걸리는 작업 중에는 화면 전체를 기다림 화면으로 바꾸고 뒤로 가기를 막는다.
    app.working?.let { w ->
        BackHandler { }
        when (w) {
            Working.IMPORT -> BusyScreen(R.drawable.illus_working, "자료를 담고 있어요", listOf("파일을 읽는 중", "폰에 안전하게 저장하는 중"), "잠시만 기다려 주세요.")
            Working.EXTRACT -> BusyScreen(
                R.drawable.illus_working, "자료를 정리하고 있어요",
                listOf("대화를 시간순으로 맞추는 중", "금액, 날짜, 계좌를 찾는 중", "신고 초안을 쓰는 중"),
                "최대 1분 걸려요. 앱을 닫지 말아 주세요.",
            )
            Working.ANALYZE -> BusyScreen(
                R.drawable.illus_done, "신고 자료를 만들고 있어요",
                listOf("의심 정황을 살피는 중", "대응 순서를 정리하는 중", "진술서 초안을 쓰는 중"),
                "최대 1분 걸려요. 앱을 닫지 말아 주세요.",
            )
        }
        return
    }
    val back = when (app.route) {
        Route.CONSENT, Route.CHAT_GUIDE -> app.collectReturn ?: Route.METHOD
        Route.KAKAO_GUIDE, Route.REVIEW -> Route.METHOD
        Route.NEXT -> Route.RESULT
        Route.REPORT -> Route.NEXT
        Route.METHOD -> Route.HOME
        Route.DRAFT -> Route.REVIEW
        Route.HOME, Route.RESULT -> null // 결과 화면은 웹뷰 뒤로 가기를 따로 처리한다
    }
    BackHandler(enabled = back != null) { back?.let { app.route = it } }
    when (app.route) {
        Route.HOME -> HomeScreen(app)
        Route.CONSENT -> ConsentScreen(app)
        Route.METHOD -> MethodScreen(app)
        Route.CHAT_GUIDE -> ChatGuideScreen(app)
        Route.KAKAO_GUIDE -> KakaoGuideScreen(app)
        Route.REVIEW -> ReviewScreen(app)
        Route.DRAFT -> DraftScreen(app)
        Route.RESULT -> ResultScreen(app)
        Route.NEXT -> NextStepsScreen(app)
        Route.REPORT -> ReportScreen(app)
    }
}
