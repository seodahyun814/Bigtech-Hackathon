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
import com.reportfit.agent.ui.AppState
import com.reportfit.agent.ui.ConsentScreen
import com.reportfit.agent.ui.DraftScreen
import com.reportfit.agent.ui.GuideScreen
import com.reportfit.agent.ui.HomeScreen
import com.reportfit.agent.ui.ReportFitTheme
import com.reportfit.agent.ui.ResultScreen
import com.reportfit.agent.ui.ReviewScreen
import com.reportfit.agent.ui.Route
import kotlinx.coroutines.launch

/**
 * 화면 흐름: 첫 화면(음성) → 접근성 고지·동의 → 모으기 안내 → 자료 확인 → 초안 확인 → 결과(웹뷰).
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
                app.busy = "공유한 자료를 담는 중…"
                app.message = runCatching { Importer(this@MainActivity, app.store).importShare(intent)?.message }
                    .getOrElse { it.message } ?: "담을 수 있는 자료가 아니에요."
                app.busy = null
                app.route = Route.GUIDE
            }
            intent.getStringExtra(EXTRA_ROUTE) == ROUTE_VOICE -> { app.route = Route.HOME; app.autoVoice = true }
            intent.getStringExtra(EXTRA_ROUTE) == ROUTE_GUIDE && app.store.current.value != null -> app.route = Route.GUIDE
        }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val ROUTE_VOICE = "voice"
        const val ROUTE_GUIDE = "guide"
    }
}

@Composable
private fun AppRoot(app: AppState) {
    val back = when (app.route) {
        Route.CONSENT, Route.GUIDE -> Route.HOME
        Route.REVIEW -> Route.GUIDE
        Route.DRAFT -> Route.REVIEW
        Route.HOME, Route.RESULT -> null // 결과 화면은 웹뷰 뒤로 가기를 따로 처리한다
    }
    BackHandler(enabled = back != null && app.busy == null) { back?.let { app.route = it } }
    when (app.route) {
        Route.HOME -> HomeScreen(app)
        Route.CONSENT -> ConsentScreen(app)
        Route.GUIDE -> GuideScreen(app)
        Route.REVIEW -> ReviewScreen(app)
        Route.DRAFT -> DraftScreen(app)
        Route.RESULT -> ResultScreen(app)
    }
}
