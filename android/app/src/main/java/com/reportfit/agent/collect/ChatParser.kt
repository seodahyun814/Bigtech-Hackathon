package com.reportfit.agent.collect

import com.reportfit.agent.store.ChatMessage

/** 화면에서 읽은 글자 하나와 그 위치(px). 접근성 노드에서 만들며, 순수 Kotlin 이라 단위 테스트할 수 있다. */
data class TextBox(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX get() = (left + right) / 2
}

data class Entry(val kind: Kind, val text: String, val side: String = "unknown", val time: String? = null) {
    enum class Kind { MESSAGE, DATE }
    /** 스크롤 사이 겹침을 찾는 기준. 시간 표시는 화면 끝에서 잘릴 수 있어 넣지 않는다. */
    val key get() = "$kind|$side|$text"
}

data class ScreenParse(val counterpart: String?, val title: String?, val entries: List<Entry>)

/**
 * 채팅 화면 해석기. 앱마다 화면 구조가 달라도 대부분 맞도록 '위치' 규칙만 쓴다.
 * - 화면 위쪽 띠: 상대 이름·채팅방 제목
 * - 아래쪽 띠: 입력창 (무시)
 * - 말풍선: 오른쪽에 붙어 있으면 나(me), 왼쪽이면 상대(other)
 * - 날짜 구분선·시간 표시는 따로 인식해 메시지에 붙인다
 * 앱별로 다른 점은 [AppProfile] 에서 조정한다.
 */
object ChatParser {
    private val DATE_FULL = Regex("""(\d{4})\s*[년.\-/]\s*(\d{1,2})\s*[월.\-/]\s*(\d{1,2})\s*일?""")
    private val DATE_SHORT = Regex("""^(\d{1,2})월\s*(\d{1,2})일""")
    private val TIME = Regex("""^(?:(오전|오후)\s*)?\d{1,2}:\d{2}$""")
    private val NOISE = setOf("뒤로", "뒤로 가기", "메뉴", "더보기", "전송", "보내기", "검색", "통화", "1")

    /**
     * @param bodyTop 대화 목록(스크롤 영역)의 위쪽 끝. 알면 이 위를 상단 띠로 본다. 모르면 화면 비율로 정한다.
     * @param bodyBottom 대화 목록의 아래쪽 끝. 이 아래(입력창)는 버린다.
     */
    fun parse(
        boxes: List<TextBox>, screenW: Int, screenH: Int, profile: AppProfile = AppProfile.GENERIC,
        bodyTop: Int? = null, bodyBottom: Int? = null,
    ): ScreenParse {
        val headerBottom = bodyTop ?: (screenH * profile.headerRatio).toInt()
        val footerTop = bodyBottom ?: (screenH * profile.footerRatio).toInt()
        val clean = boxes.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() && it.text !in NOISE }

        val header = clean.filter { it.bottom <= headerBottom }.sortedWith(compareBy({ it.top }, { it.left }))
            .map { it.text }.filterNot { TIME.matches(it) }
        val counterpart = header.firstOrNull()
        val title = header.drop(1).firstOrNull { it != counterpart }

        val body = clean.filter { it.top >= headerBottom && it.top < footerTop }
            .sortedWith(compareBy({ it.top }, { it.left }))

        val entries = mutableListOf<Entry>()
        val spans = mutableListOf<IntRange>() // 각 항목의 세로 범위(시간 표시를 붙일 때 사용)
        for (b in body) {
            val date = dateLabel(b.text)
            when {
                date != null && b.text.length <= 30 -> { entries += Entry(Entry.Kind.DATE, date); spans += b.top..b.bottom }
                TIME.matches(b.text) -> attachTime(entries, spans, b)
                b.text == counterpart -> Unit // 상대 말풍선 위 이름표
                else -> { entries += Entry(Entry.Kind.MESSAGE, b.text, sideOf(b, screenW, profile)); spans += b.top..b.bottom }
            }
        }
        return ScreenParse(counterpart, title, entries)
    }

    fun sideOf(b: TextBox, screenW: Int, profile: AppProfile = AppProfile.GENERIC): String {
        val l = b.left.toFloat() / screenW
        val r = b.right.toFloat() / screenW
        return when {
            l < 0.12f && r > 0.88f -> "unknown" // 가운데 꽉 찬 안내 문구
            r > profile.meRightEdge && l > 0.2f -> "me"
            l < profile.otherLeftEdge -> "other"
            b.centerX > screenW / 2 -> "me"
            else -> "other"
        }
    }

    /** 날짜 구분선을 '2026년 12월 5일' 형식으로 맞춘다. 연도가 없으면 원문 그대로 둔다. */
    fun dateLabel(text: String): String? {
        DATE_FULL.find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return "${y}년 ${mo.toInt()}월 ${d.toInt()}일"
        }
        return if (DATE_SHORT.containsMatchIn(text)) text else null
    }

    /** 시간 표시는 세로로 겹치는(말풍선 옆 아래·가운데·위 어디든) 가장 가까운 메시지에 붙인다. */
    private fun attachTime(entries: MutableList<Entry>, spans: List<IntRange>, time: TextBox) {
        val cy = (time.top + time.bottom) / 2
        for (i in entries.indices.reversed()) {
            val e = entries[i]
            if (e.kind != Entry.Kind.MESSAGE) return
            if (cy in (spans[i].first - 10)..(spans[i].last + 40)) {
                if (e.time == null) entries[i] = e.copy(time = time.text)
                return
            }
            if (spans[i].last < time.top - 40) return
        }
    }

}

/**
 * 위로 스크롤하며 모은 화면들을 하나의 대화로 합친다.
 * 새 화면(더 오래된 내용)의 아래쪽이 이미 모은 대화의 앞부분과 겹치므로, 겹치는 만큼 빼고 앞에 붙인다.
 */
object ChatMerger {
    data class Result(val entries: List<Entry>, val added: Int)

    fun prepend(collected: List<Entry>, screen: List<Entry>): Result {
        if (collected.isEmpty()) return Result(screen, screen.size)
        val keys = collected.map { it.key }
        val screenKeys = screen.map { it.key }
        // 스크롤이 덜 됐거나 되돌아와 이미 모은 구간이 그대로 보이면 새 내용이 없다.
        if (screenKeys.isEmpty() || keys.windowed(screenKeys.size).any { it == screenKeys }) return Result(collected, 0)
        val max = minOf(screen.size, collected.size)
        for (k in max downTo 1) {
            if (screenKeys.takeLast(k) == keys.take(k)) {
                // 겹치는 부분은 이미 모은 쪽을 쓰되, 그쪽에 없던 시간 표시는 채운다.
                val overlap = collected.take(k).mapIndexed { i, e -> if (e.time == null) e.copy(time = screen[screen.size - k + i].time) else e }
                return Result(screen.dropLast(k) + overlap + collected.drop(k), screen.size - k)
            }
        }
        return Result(screen + collected, screen.size)
    }

    /** 날짜 구분선을 아래 메시지들에 이어 붙여 서버 형식으로 바꾼다. */
    fun toMessages(entries: List<Entry>): List<ChatMessage> {
        var date: String? = null
        return entries.mapNotNull { e ->
            when (e.kind) {
                Entry.Kind.DATE -> { date = e.text; null }
                Entry.Kind.MESSAGE -> ChatMessage(side = e.side, text = e.text, timeLabel = e.time, dateLabel = date)
            }
        }
    }
}

/** 앱별 화면 차이 조정값. 실제 기기에서 uiautomator dump 로 확인하고 맞춘다(docs/android/04-dev-setup.md §5). */
data class AppProfile(
    val packageName: String,
    val label: String,
    val isMarket: Boolean,
    val headerRatio: Float = 0.12f,
    val footerRatio: Float = 0.88f,
    val meRightEdge: Float = 0.85f,
    val otherLeftEdge: Float = 0.3f,
) {
    companion object {
        val GENERIC = AppProfile("", "채팅", false)
        // TODO(W1): 실제 기기에서 당근·카카오톡 화면을 덤프해 비율을 조정한다.
        val DAANGN = AppProfile("com.towneers.www", "당근", true)
        val KAKAO = AppProfile("com.kakao.talk", "카카오톡", false)
        val TESTCHAT = AppProfile("com.reportfit.testchat", "동네마켓", true) // 시연용 가짜 중고거래 앱

        fun of(pkg: String?): AppProfile? = listOf(DAANGN, KAKAO, TESTCHAT).firstOrNull { it.packageName == pkg }
    }
}
