package com.reportfit.agent.collect

import android.os.SystemClock
import com.reportfit.agent.store.CaseStore
import com.reportfit.agent.store.EvidenceItem
import kotlinx.coroutines.delay

/** 에이전트가 앱을 오가며 일할 때 서비스에 요구하는 동작. */
interface AgentHost : CollectorHost {
    /** 그 앱을 맨 앞으로 연다. */
    fun launch(packageName: String): Boolean
    /** 화면 글자 중 [match] 에 맞는 것을 눌러 연다. [maxTop] 을 주면 화면 위쪽(그 y 위)만 찾는다. */
    suspend fun clickText(maxTop: Int? = null, match: (String) -> Boolean): Boolean
    /** 뒤로 가기 */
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
    private val who = target.partner ?: "피해가 의심되는 대화"

    /** 끝까지 해냈으면 true. 중간에 못 하면 Failed 상태를 남기고 false. */
    suspend fun run(): Boolean {
        step("${app.label} 앱을 여는 중")
        if (!host.launch(app.packageName)) return fail("${app.label} 앱을 열지 못했어요")
        if (!waitFor(8000) { host.foregroundPackage == app.packageName }) return fail("${app.label} 앱이 열리지 않았어요")
        delay(1200)
        if (stopRequested()) return stopped()

        step("채팅 목록에서 ${who} 대화를 찾는 중")
        val name = target.partner?.let(::norm)
        val pick: (String) -> Boolean = { t -> if (name != null) norm(t).contains(name) else SUSPICIOUS.containsMatchIn(t) }
        var found = host.clickText(match = pick)
        // 당근·카카오톡은 첫 화면이 홈·친구 탭이라, 못 찾으면 아래쪽 [채팅] 탭을 눌러 목록을 연 뒤 다시 찾는다
        if (!found && host.clickText { norm(it) == "채팅" || norm(it).startsWith("채팅탭") }) {
            delay(1500)
            found = host.clickText(match = pick)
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

    /** 눌러서 새 화면이 열렸으면(화면 글자가 바뀌었으면) true */
    private suspend fun open(maxTop: Int, match: (String) -> Boolean): Boolean {
        val before = host.snapshot().signature
        if (!host.clickText(maxTop, match)) return false
        return waitFor(3000) { host.snapshot().signature != before }.also { if (it) delay(900) }
    }

    private suspend fun waitFor(ms: Long, ok: () -> Boolean): Boolean {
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
        private fun norm(s: String) = s.replace(Regex("""\s+"""), "").lowercase()
    }
}
