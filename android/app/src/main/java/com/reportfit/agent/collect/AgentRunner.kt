package com.reportfit.agent.collect

import android.os.SystemClock
import com.reportfit.agent.store.CaseStore
import com.reportfit.agent.store.EvidenceItem
import kotlinx.coroutines.delay

/** 에이전트가 앱을 오가며 일할 때 서비스에 요구하는 동작. */
interface AgentHost : CollectorHost {
    /** 그 앱을 맨 앞으로 연다. */
    fun launch(packageName: String): Boolean
    /**
     * 화면 글자 중 [match] 에 맞는 것을 눌러 연다. [maxTop] 을 주면 화면 위쪽(그 y 위)만 찾는다.
     * [touch] 면 접근성 클릭 대신 글자 위치를 손가락처럼 누른다(KREAM처럼 클릭 동작이 엉뚱한 부모에 걸린 화면용).
     */
    suspend fun clickText(maxTop: Int? = null, touch: Boolean = false, match: (String) -> Boolean): Boolean

    /**
     * 접근성 트리에 글자가 없는 화면용: 화면을 찍어 폰 안에서 글자를 인식하고, [match] 에 맞는 줄을 손가락처럼 누른다.
     * 찍은 화면은 저장하지 않고 바로 버린다.
     */
    suspend fun clickTextOnScreen(match: (String) -> Boolean): Boolean = false    /** 뒤로 가기 */
    fun back()
}

/**
 * 말 한마디로 시작하는 에이전트 수집. 사용자가 "○○한테 사기당했어요"라고 말한 사건에서만, 그 상대와의 대화만 모은다.
 * 1. 그 앱을 연다 → 2. 채팅 목록에서 그 상대(이름이 없으면 피해 정황이 보이는 대화)를 찾아 들어간다
 * → 3. 대화를 맨 위까지 넘기며 모은다(CollectionScript) → 4. 판매 게시글 → 5. 상대 프로필을 한 장씩 담는다.
 * 사용자는 화면 오른쪽 [멈추기]로 언제든 끊을 수 있다. 다른 대화방은 열지 않는다.
 */
class AgentRunner(
    private val host: AgentHost,
    private val store: CaseStore,
    private val target: AgentTarget,
    private val stopRequested: () -> Boolean,
) {
    private val app = target.app
    private val who = target.partner ?: "피해가 의심되는"

    /** 끝까지 해냈으면 true. 중간에 못 하면 Failed 상태를 남기고 false. */
    suspend fun run(): Boolean {
        step("${app.label} 앱을 여는 중")
        if (!host.launch(app.packageName)) return fail("${app.label} 앱을 열지 못했어요")
        if (!waitFor(8000) { host.foregroundPackage == app.packageName }) return fail("${app.label} 앱이 열리지 않았어요")
        delay(1200)
        if (stopRequested()) return stopped()
        closePopup()
        if (!app.hasChat) return collectHistory()

        step("채팅 목록에서 ${who} 대화를 찾는 중")
        val name = target.partner?.let(::norm)
        val pick: (String) -> Boolean = { t -> if (name != null) norm(t).contains(name) else SUSPICIOUS.containsMatchIn(t) }
        var found = host.clickText(match = pick)
        if (!found) closePopup(waitMs = 0) // 늦게 뜬 팝업이 탭을 가리고 있으면 한 번 더 닫는다
        // 당근·카카오톡·번개장터는 첫 화면이 홈·친구 탭이라, 못 찾으면 아래쪽 채팅 탭([채팅]·[번개톡])을 눌러 목록을 연 뒤 다시 찾는다
        val tabs = app.chatTabs.map(::norm)
        if (!found && host.clickText { t -> norm(t).let { n -> n in tabs || tabs.any { n.startsWith(it + "탭") } } }) {
            // 목록은 서버에서 늦게 받아 그리기도 한다(번개장터). 뜰 때까지 몇 초 동안 다시 찾아 본다.
            // 탭을 연 뒤에 뜨는 팝업도 있다(당근: 배터리 '제한 없음' 권한 안내). 보이면 닫고 다시 찾는다.
            found = waitFor(12000) {
                if (popupShown()) dismissPopup()
                host.clickText(match = pick)
            }
            // 그래도 없으면 목록이 접근성으로 안 읽히는 화면일 수 있다(번개장터 번개톡). 화면 글자 인식으로 한 번 더 찾는다.
            repeat(2) { if (!found) { found = host.clickTextOnScreen(pick); if (!found) delay(1500) } }
        }
        if (!found) return fail("채팅 목록에서 ${who} 대화를 찾지 못했어요. 그 채팅방을 열고 [여기서부터 모으기]를 눌러 주세요.")
        delay(1500)
        if (stopRequested()) return stopped()

        // 대화 모으기(기존 규칙 수집을 그대로 쓴다)
        val before = store.current.value?.items?.size ?: 0
        CollectionScript(host, store, app, stopRequested).collectScroll()
        if (Collection.state.value is Collection.State.Failed) return false
        if (stopRequested()) return stopped()
        val chat = store.current.value?.items?.drop(before)?.firstOrNull { it.kind == EvidenceItem.CHAT_SCROLL }?.chat
        val counterpart = target.partner ?: chat?.counterpart

        val headerBottom = (host.screenHeight * 0.2f).toInt()
        // 판매 게시글: 채팅방 위쪽의 물건·가격 줄
        step("판매 게시글을 담는 중")
        if (open(headerBottom) { PRICE.containsMatchIn(it) }) {
            CollectionScript(host, store, app, stopRequested).collectSingle()
            step("채팅방으로 돌아가는 중") // 한 장 담은 직후의 수동용 완료 화면이 깜빡이지 않게
            host.back(); delay(1200)
        }
        if (stopRequested()) return stopped()
        // 상대 프로필: 채팅방 위쪽의 상대 이름
        step("${counterpart ?: "상대"} 프로필을 담는 중")
        val cp = counterpart?.let(::norm)
        if (cp != null && open(headerBottom) { norm(it) == cp }) {
            CollectionScript(host, store, app, stopRequested).collectSingle()
            step("모은 자료를 정리하는 중")
            host.back(); delay(800)
        }
        return true
    }

    /**
     * 채팅이 없는 앱(KREAM): 정해진 순서(MY › 구매 내역)로 거래 내역을 열어 목록을 위에서부터 담고,
     * 사용자가 상대·물건 이름을 말했으면 그 거래 한 건의 상세 화면도 한 장 담는다.
     */
    private suspend fun collectHistory(): Boolean {
        val path = app.historyPath ?: return fail("${app.label}에서 모을 화면을 몰라요")
        for (names in path) {
            val want = names.map(::norm)
            step("${app.label} › ${names.first()} 화면을 여는 중")
            if (!open(null) { norm(it) in want }) {
                if (host.snapshot().boxes.any { LOGIN.containsMatchIn(it.text) }) {
                    return fail("${app.label}에 로그인한 뒤 다시 시도해 주세요.")
                }
                return fail("${app.label}에서 [${names.first()}]를 찾지 못했어요. 그 거래 화면을 직접 열고 [이 화면만 담기]를 눌러 주세요.")
            }
            if (stopRequested()) return stopped()
        }
        val title = app.historyTitle?.let(::norm)
        if (title != null && host.snapshot().boxes.none { norm(it.text) == title }) {
            return fail("${app.label}에서 ${app.historyTitle} 화면을 찾지 못했어요. 그 거래 화면을 직접 열고 [이 화면만 담기]를 눌러 주세요.")
        }
        step("거래 내역을 담는 중")
        CollectionScript(host, store, app, stopRequested).collectSingle()
        if (Collection.state.value is Collection.State.Failed) return false
        // 거래 상태별 탭(진행 중·종료)도 한 장씩 담는다. 탭은 화면 위쪽 1/4 안에서만 찾는다.
        for (tab in app.historyTabs) {
            if (stopRequested()) return stopped()
            step("${tab} 거래를 담는 중")
            val before = host.snapshot().signature
            if (host.clickText(maxTop = host.screenHeight / 4, touch = true) { norm(it) == norm(tab) }) {
                // 탭 내용이 실제로 바뀔 때까지 기다렸다가 담는다(바로 찍으면 이전 탭이 찍힌다)
                waitFor(3000) { host.snapshot().signature != before }
                delay(800)
                CollectionScript(host, store, app, stopRequested).collectSingle()
            }
        }
        if (stopRequested()) return stopped()
        val name = target.partner?.let(::norm)
        if (name != null) {
            step("${target.partner} 거래 상세를 담는 중")
            if (open(null) { norm(it).contains(name) }) {
                CollectionScript(host, store, app, stopRequested).collectSingle()
                step("모은 자료를 정리하는 중")
                host.back(); delay(800)
            }
        }
        return true
    }

    /**
     * 앱을 열면 조금 늦게 뜨는 광고·공지 팝업(번개장터 '일주일간 보지 않기' 등)은 뒤로 가기로 닫는다. 팝업 버튼은 누르지 않는다.
     * 번개장터는 첫 화면이 뜨고 2~3초 뒤에 팝업이 올라와서 [waitMs] 동안 지켜본다.
     */
    private suspend fun closePopup(waitMs: Long = 3500) {
        val seen = waitFor(waitMs) { popupShown() }
        if (seen) dismissPopup()
    }

    /**
     * 팝업을 닫는다. 기본은 뒤로 가기(버튼을 누르지 않아 사용자 설정을 바꾸지 않는다).
     * 당근 '권한 변경이 필요해요'는 뒤로 가기로 닫히지 않아 [확인]을 누른다 → 폰의 배터리 설정 화면이 열리는데,
     * 거기서는 아무것도 바꾸지 않고 뒤로 가서 앱으로 돌아온다.
     */
    private suspend fun dismissPopup() {
        host.back(); delay(1000)
        if (host.snapshot().boxes.any { PERMISSION_NAG.containsMatchIn(it.text) }) {
            host.clickText { norm(it) == "확인" }; delay(1800)
        }
        val tabs = app.chatTabs.map(::norm)
        // 앱 아래쪽 탭이 안 보이면 앱 밖(설정 화면)으로 나간 것이다
        if (app.hasChat && host.snapshot().boxes.none { norm(it.text) in tabs }) { host.back(); delay(1500) }
    }

    private fun popupShown() = host.snapshot().boxes.any { POPUP.containsMatchIn(it.text) }

    /** 눌러서 새 화면이 열렸으면(화면 글자가 바뀌었으면) true */
    private suspend fun open(maxTop: Int?, match: (String) -> Boolean): Boolean {
        val before = host.snapshot().signature
        if (!host.clickText(maxTop, match = match)) return false
        if (waitFor(3000) { host.snapshot().signature != before }) return true.also { delay(900) }
        // 눌렀는데 화면이 그대로면, 같은 글자를 손가락처럼 한 번 더 눌러 본다
        if (!host.clickText(maxTop, touch = true, match = match)) return false
        return waitFor(3000) { host.snapshot().signature != before }.also { if (it) delay(900) }
    }

    private suspend fun waitFor(ms: Long, ok: suspend () -> Boolean): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (ok()) return true; delay(200) }
        return ok()
    }

    private fun step(text: String) = Collection.set(Collection.State.Running(0, 0, step = text))
    private fun fail(msg: String) = false.also { Collection.set(Collection.State.Failed(msg)) }
    private fun stopped() = false.also { Collection.set(Collection.State.Done(0, 0, "멈춤을 눌러 여기까지 모았어요")) }

    companion object {
        private val SUSPICIOUS = Regex("""입금|송금|계좌|환불|신고|연락이\s*안|잠수|사기|보내\s*주세요""")
        private val PRICE = Regex("""\d[\d,]*\s*원""")
        // 광고 팝업('일주일간 보지 않기')과 KREAM 로그인 직후의 관심 브랜드 고르기 화면. 뒤로 가기로만 닫는다
        // 광고·안내 팝업의 '보지 않기' 버튼, KREAM 관심 브랜드 고르기, 당근 '권한 변경이 필요해요'(배터리 제한 없음 안내, 버튼 '다시보지않기')
        // 버튼은 누르지 않고 뒤로 가기로만 닫는다(사용자 설정을 바꾸지 않게)
        private val POPUP = Regex("""(오늘|하루|일주일|7일)간?\s*(동안\s*)?(다시\s*)?보지\s*않기|^다시\s*보지\s*않기$|관심\s*있는\s*브랜드를|권한\s*변경이\s*필요해요""")
        private val PERMISSION_NAG = Regex("""권한\s*변경이\s*필요해요""")
        private val LOGIN = Regex("""로그인""")
        // U+FFFC(글자 사이 그림 자리, 번개장터 '공식' 배지)도 공백처럼 지운다
        private fun norm(s: String) = s.replace(Regex("""[\s￼]+"""), "").lowercase()
    }
}
