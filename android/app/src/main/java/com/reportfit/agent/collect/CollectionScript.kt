package com.reportfit.agent.collect

import com.reportfit.agent.store.CaseStore
import com.reportfit.agent.store.ChatCapture
import com.reportfit.agent.store.EvidenceItem
import com.reportfit.agent.store.ImageRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.os.SystemClock

/** 수집 진행 상황. 오버레이와 앱 화면이 함께 본다. */
object Collection {
    sealed interface State {
        data object Idle : State
        /** [step] 이 있으면 에이전트가 지금 하는 일(예: "채팅 목록에서 ○○ 대화를 찾는 중") */
        data class Running(val pages: Int, val messages: Int, val step: String? = null) : State
        data class Done(val pages: Int, val messages: Int, val reason: String) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    internal fun set(s: State) { _state.value = s }
    /** 안내 띠를 닫으면 쉬는 상태로 돌린다 */
    fun reset() { if (_state.value !is State.Running) _state.value = State.Idle }
}

/** 수집 스크립트가 서비스에 요구하는 동작. 서비스 없이 시험하거나 기기별로 바꿀 수 있게 분리한다. */
interface CollectorHost {
    val foregroundPackage: String?
    val screenWidth: Int
    val screenHeight: Int
    fun snapshot(): ScreenReader.Snapshot
    /** 화면을 찍어 저장한다. 화면 보호(FLAG_SECURE) 등으로 막히면 null. */
    suspend fun capture(caseId: String): ImageRef?
    /** 대화를 위로(과거 쪽으로) 넘긴다. */
    suspend fun scrollBackward(snap: ScreenReader.Snapshot): Boolean
}

/**
 * 규칙 기반 수집 절차. 사용자가 오버레이 버튼을 눌렀을 때만 실행되며, 정해진 순서만 반복한다.
 * 읽기 → 찍기(1초 이상 간격) → 위로 넘기기 → 화면이 멈출 때까지 기다리기.
 * 멈추는 조건: 새 메시지가 두 번 연속 없음(맨 위 도달) · 40장 · 사용자가 멈춤 · 다른 앱으로 바뀜.
 * AI 는 어떤 단계도 결정하지 않는다(Google Play 접근성 정책, docs/android/03-policy-privacy.md).
 */
class CollectionScript(
    private val host: CollectorHost,
    private val store: CaseStore,
    private val profile: AppProfile,
    private val stopRequested: () -> Boolean,
) {
    private var lastShot = 0L

    suspend fun collectScroll() {
        val caseId = store.current.value?.caseId ?: return Collection.set(Collection.State.Failed("진행 중인 사건이 없어요"))
        var entries = emptyList<Entry>()
        val images = mutableListOf<ImageRef>()
        var counterpart: String? = null
        var title: String? = null
        var noNew = 0
        var reason = "대화 맨 위까지 모았어요"
        Collection.set(Collection.State.Running(0, 0))

        for (page in 0 until MAX_PAGES) {
            if (stopRequested()) { reason = "멈춤을 눌러 여기까지 모았어요"; break }
            if (host.foregroundPackage != profile.packageName) { reason = "다른 화면으로 바뀌어 멈췄어요"; break }

            val snap = host.snapshot()
            val parse = parse(snap)
            counterpart = counterpart ?: parse.counterpart
            title = title ?: parse.title
            val merged = ChatMerger.prepend(entries, parse.entries)
            if (page == 0 || merged.added > 0) {
                entries = merged.entries
                shot(caseId)?.let(images::add)
                noNew = 0
            } else {
                noNew++
            }
            Collection.set(Collection.State.Running(images.size, entries.count { it.kind == Entry.Kind.MESSAGE }))
            if (noNew >= 2) break
            if (page == MAX_PAGES - 1) { reason = "최대 ${MAX_PAGES}장까지 모았어요"; break }

            host.scrollBackward(snap)
            waitStable(snap.signature)
        }

        val messages = ChatMerger.toMessages(entries)
        if (images.isEmpty() && messages.isEmpty()) {
            return Collection.set(Collection.State.Failed("화면에서 대화를 찾지 못했어요"))
        }
        store.addItem(
            EvidenceItem(
                id = "", kind = EvidenceItem.CHAT_SCROLL,
                sourceApp = profile.packageName, sourceLabel = profile.label,
                images = images.reversed(), // 오래된 화면이 앞에 오도록
                chat = ChatCapture(title = title, counterpart = counterpart, messages = messages),
            ),
        )
        Collection.set(Collection.State.Done(images.size, messages.size, reason))
    }

    suspend fun collectSingle() {
        val caseId = store.current.value?.caseId ?: return Collection.set(Collection.State.Failed("진행 중인 사건이 없어요"))
        Collection.set(Collection.State.Running(0, 0))
        val snap = host.snapshot()
        val parse = parse(snap)
        val image = shot(caseId)
        val messages = ChatMerger.toMessages(parse.entries)
        store.addItem(
            EvidenceItem(
                id = "", kind = EvidenceItem.SINGLE_SCREEN,
                sourceApp = profile.packageName, sourceLabel = profile.label,
                images = listOfNotNull(image),
                chat = if (messages.isEmpty()) null else ChatCapture(parse.title, parse.counterpart, messages),
                screenText = snap.boxes.map { it.text },
            ),
        )
        Collection.set(Collection.State.Done(if (image == null) 0 else 1, messages.size, "이 화면을 담았어요"))
    }

    private fun parse(snap: ScreenReader.Snapshot) = ChatParser.parse(
        snap.boxes, host.screenWidth, host.screenHeight, profile,
        bodyTop = snap.listBounds?.top, bodyBottom = snap.listBounds?.bottom,
    )

    /** 안드로이드는 화면 찍기 사이 간격이 1초보다 짧으면 거절한다. */
    private suspend fun shot(caseId: String): ImageRef? {
        val wait = MIN_SHOT_INTERVAL_MS - (SystemClock.elapsedRealtime() - lastShot)
        if (wait > 0) delay(wait)
        return host.capture(caseId).also { lastShot = SystemClock.elapsedRealtime() }
    }

    /** 스크롤이 끝나 화면 글자가 두 번 연속 같아질 때까지 기다린다(최대 2.5초). */
    private suspend fun waitStable(before: String) {
        var last = before
        var same = 0
        val deadline = SystemClock.elapsedRealtime() + 2500
        delay(250)
        while (SystemClock.elapsedRealtime() < deadline) {
            val sig = host.snapshot().signature
            if (sig == last) { if (++same >= 2) return } else { same = 0; last = sig }
            delay(150)
        }
    }

    companion object {
        const val MAX_PAGES = 40
        const val MIN_SHOT_INTERVAL_MS = 1100L
    }
}
