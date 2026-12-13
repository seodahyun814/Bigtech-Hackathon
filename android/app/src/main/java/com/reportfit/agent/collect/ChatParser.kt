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
    // 버튼 이름(접근성 설명)이 글자로 읽히는 것들. 당근은 영어 'Navigate back' 등을 쓴다
    private val NOISE = setOf(
        "뒤로", "뒤로 가기", "돌아가기", "메뉴", "더보기", "전송", "보내기", "검색", "통화", "1",
        "Navigate back", "Navigate up", "위로 이동", "공유하기", "검색하기", "당근전화 걸기",
    )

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
        // U+FFFC: 글자 사이에 끼운 그림(번개장터 '공식' 배지 등) 자리표시
        val clean = boxes.map { it.copy(text = it.text.replace('￼', ' ').trim()) }
            .filter { it.text.isNotEmpty() && it.text !in NOISE && profile.noise?.containsMatchIn(it.text) != true }
            // 여러 줄 글자인데 높이가 한 줄도 안 되면 화면 끝에 가려 거의 안 보이는 것이다(번개장터 상품 카드). 다음 화면에서 온전히 담긴다.
            .filterNot { b -> b.text.count { it == '\n' } >= 1 && b.bottom - b.top < (b.text.count { it == '\n' } + 1) * 20 }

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
                TIME.matches(b.text) -> attachTime(entries, spans, b, profile.timeGap)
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
    private fun attachTime(entries: MutableList<Entry>, spans: List<IntRange>, time: TextBox, gap: Int) {
        val cy = (time.top + time.bottom) / 2
        for (i in entries.indices.reversed()) {
            val e = entries[i]
            if (e.kind != Entry.Kind.MESSAGE) return
            if (cy in (spans[i].first - 10)..(spans[i].last + gap)) {
                if (e.time == null) entries[i] = e.copy(time = time.text)
                return
            }
            if (spans[i].last < time.top - gap) return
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
        // 꼭 맞는 겹침이 없을 때: 화면에 고정된 안내 띠나 끝에 걸친 항목 때문에 순서가 조금 어긋났을 수 있다.
        // 이미 모은 대화의 첫 항목이 새 화면 어디에 있는지 찾아, 뒤따르는 항목이 가장 많이 일치하는 자리를 겹침 시작으로 본다.
        // 화면 뒷부분(j부터)이 모은 대화의 앞부분에 몇 개나 들어 있는지 센다. 어긋난 항목은 하나까지 봐준다.
        fun matched(j: Int): Int {
            val tail = screenKeys.drop(j)
            val head = keys.take(tail.size + 1).toSet()
            return tail.count { it in head }
        }
        val best = screen.indices.filter { screenKeys[it] == keys[0] }.maxByOrNull(::matched)
        if (best != null) {
            val tail = screen.size - best
            val hit = matched(best)
            if (hit >= minOf(2, tail) && tail - hit <= 1) return Result(screen.take(best) + collected, best)
        }
        // 그래도 안 맞으면(스크롤 중에 읽혀 순서가 한 칸 어긋난 화면, 당근): 이미 모은 앞부분에 있는 메시지는
        // 같은 개수만큼 지우고(같은 말을 두 번 한 경우를 위해 개수까지 센다) 남은 새 메시지만 화면 순서대로 앞에 붙인다.
        val left = keys.take(screen.size + 2).groupingBy { it }.eachCount().toMutableMap()
        val fresh = screen.asReversed().filter { e ->
            val n = left[e.key] ?: 0
            if (n > 0) { left[e.key] = n - 1; false } else true
        }.asReversed()
        if (screen.size - fresh.size >= 2) return Result(fresh + collected, fresh.size)
        return Result(screen + collected, screen.size)
    }

    /**
     * 스크롤 직후 화면에 잠깐 남은 잔상(당근: 날짜 구분선 위에 한 번 더 읽힌 말풍선)을 지운다.
     * 시간 표시가 없는 메시지인데, 날짜 구분선을 사이에 두고 바로 뒤(3칸 안)에 같은 메시지가 또 있으면 잔상으로 본다.
     */
    fun dropGhosts(entries: List<Entry>): List<Entry> = entries.filterIndexed { i, e ->
        if (e.kind != Entry.Kind.MESSAGE || e.time != null) return@filterIndexed true
        val ahead = entries.subList(i + 1, minOf(entries.size, i + 4))
        val twin = ahead.indexOfFirst { it.key == e.key }
        !(twin > 0 && ahead.take(twin).any { it.kind == Entry.Kind.DATE })
    }

    /** 날짜 구분선을 아래 메시지들에 이어 붙여 서버 형식으로 바꾼다. */
    fun toMessages(entries: List<Entry>): List<ChatMessage> {
        var date: String? = null
        return dropGhosts(entries).mapNotNull { e ->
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
    /** 사용자 말에서 이 앱을 가리키는 표현 */
    val spoken: Regex? = null,
    /** 아래쪽 탭 중 채팅 목록을 여는 탭 이름(공백 무시) */
    val chatTabs: List<String> = listOf("채팅"),
    /**
     * 판매자와 직접 채팅하지 않는 앱(KREAM 등)은 채팅 대신 거래 내역을 담는다.
     * 차례로 누를 화면 글자들. 한 단계 안의 여러 이름 중 하나만 맞으면 된다(공백 무시).
     */
    val historyPath: List<List<String>>? = null,
    /** 거래 내역 화면에 도착했는지 확인할 제목 */
    val historyTitle: String? = null,
    /** 거래 내역 첫 탭을 담은 뒤 차례로 눌러 담을 탭들 */
    val historyTabs: List<String> = emptyList(),
    /** 시간 표시가 말풍선 아래로 이만큼(px)까지 떨어져 있어도 그 말풍선의 시간으로 본다 */
    val timeGap: Int = 40,
    /** 대화가 아닌 앱 고정 문구(화면에 떠 있는 안내 띠, 대화방 맨 위 프로필 줄 등). 맞으면 버린다 */
    val noise: Regex? = null,
) {
    val hasChat get() = historyPath == null

    companion object {
        val GENERIC = AppProfile("", "채팅", false)
        // TODO(W1): 실제 기기에서 당근·카카오톡 화면을 덤프해 비율을 조정한다.
        // 당근: 채팅방 위쪽에 상대 이름 · 매너온도(36.5℃) · 동네. 시간은 말풍선 옆 아래(SM-A908N 덤프로 확인)
        val DAANGN = AppProfile("com.towneers.www", "당근", true, spoken = Regex("당근"), noise = Regex("""^\d{1,2}\.\d\s*℃$"""))
        val KAKAO = AppProfile("com.kakao.talk", "카카오톡", false, spoken = Regex("카톡|카카오"))
        // 번개장터: 채팅 탭 이름이 '번개톡'. 채팅방은 RecyclerView + 위쪽 상대 이름(SM-A908N 덤프로 확인)
        val BUNJANG = AppProfile(
            "kr.co.quicket", "번개장터", true,
            spoken = Regex("번개\\s*장터|번장|번개톡"),
            chatTabs = listOf("번개톡", "채팅"),
            timeGap = 90, // 시간이 말풍선 아래 50~70px 에 따로 붙는다
            // 채팅방 위에 떠 있는 안내 띠, 대화 맨 위 상점 프로필(별점·후기·거래내역 수), 상품 카드의 [상품상세 보기] 버튼
            noise = Regex("""외부\s*거래\s*유도|사기\s*감지\s*시스템|^\d\.\d$|^[・·∙]\s*(후기|거래내역)\s*\d+$|^상품상세\s*보기$"""),
        )
        // KREAM: 회사가 중개하는 거래라 판매자와의 채팅이 없다 → MY › 구매 내역을 담는다.
        // '핸드크림' 같은 물건 이름에 걸리지 않게 앞에 한글이 붙은 '크림'은 앱 이름으로 보지 않는다.
        val KREAM = AppProfile(
            "com.fstudio.kream", "KREAM", true,
            spoken = Regex("(?<![가-힣])크림|(?i)kream"),
            // MY 화면의 '구매 내역'은 섹션 제목일 뿐이고, 그 아래 [전체]를 눌러야 목록(구매 내역 화면)이 열린다(SM-A908N 확인).
            // '구매'만으로는 누르지 않는다: 상품 화면의 [구매] 버튼을 누를 수 있어서(결제 버튼은 누르지 않는 정책)
            historyPath = listOf(listOf("MY", "마이"), listOf("전체")),
            historyTitle = "구매 내역",
            historyTabs = listOf("진행 중", "종료"),
        )
        val TESTCHAT = AppProfile("com.reportfit.testchat", "동네마켓", true, spoken = Regex("동네마켓")) // 시연용 가짜 중고거래 앱

        /** 지원하는 실제 앱(시연용 동네마켓 제외) */
        val REAL = listOf(DAANGN, BUNJANG, KREAM, KAKAO)
        val ALL = REAL + TESTCHAT

        fun of(pkg: String?): AppProfile? = ALL.firstOrNull { it.packageName == pkg }
    }
}
