package com.reportfit.agent.ui

import com.reportfit.agent.collect.AgentTarget
import com.reportfit.agent.collect.CollectorService
import kotlinx.coroutines.delay

/**
 * 말 한마디로 시작한 사건을 에이전트에게 맡긴다. 동의와 채팅 모으기 권한이 있으면 바로 시작하고,
 * 없으면 동의·권한 화면을 먼저 보여 준 뒤([AppState.pendingMission]) 켜지는 대로 이어서 시작한다.
 */
fun launchAgent(app: AppState, target: AgentTarget) {
    val service = CollectorService.instance
    if (app.consentGiven && service != null) {
        app.pendingMission = null
        val what = if (target.app.hasChat) "${target.partner ?: "피해"} 대화를 찾아" else "구매 내역을"
        app.notice = AppNotice("에이전트가 ${target.app.label}에서 $what 모으고 있어요.", BannerKind.INFO)
        app.route = Route.METHOD // 돌아오면 볼 화면. 에이전트가 끝나면 자료 확인으로 바로 넘어간다
        service.runMission(target)
    } else {
        app.pendingMission = target
        app.route = if (app.consentGiven) Route.CHAT_GUIDE else Route.CONSENT
    }
}

/** 권한을 막 켰을 때는 서비스가 붙을 때까지 잠깐 기다렸다가 남은 일을 시작한다. */
suspend fun resumePendingAgent(app: AppState) {
    val target = app.pendingMission ?: return
    repeat(15) { if (CollectorService.instance != null) return launchAgent(app, target); delay(200) }
}
