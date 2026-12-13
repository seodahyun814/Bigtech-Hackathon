package com.reportfit.agent.collect

import com.reportfit.agent.store.Masking
import com.reportfit.agent.voice.IntentRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatParserTest {
    private val w = 1080
    private val h = 2400

    // 화면 위에서부터: 상단 띠(상대 이름·제목) / 날짜 구분선 / 상대 말풍선+시간 / 내 말풍선+시간 / 입력창
    private val screen = listOf(
        TextBox("판매왕123", 160, 90, 500, 150),
        TextBox("아이패드 미니 6 팝니다", 160, 160, 700, 210),
        TextBox("2026년 12월 5일 금요일", 330, 330, 750, 380),
        TextBox("판매왕123", 150, 420, 400, 460),
        TextBox("안전결제는 안 돼요. 계좌로 보내주세요", 150, 470, 780, 560),
        TextBox("오후 3:12", 790, 520, 900, 560),
        TextBox("45만원 입금했습니다", 560, 620, 1040, 700),
        TextBox("오후 3:20", 440, 660, 550, 700),
        TextBox("메시지를 입력하세요", 120, 2200, 800, 2280),
        TextBox("전송", 900, 2200, 1040, 2280),
    )

    @Test fun parsesHeaderSidesDatesAndTimes() {
        val p = ChatParser.parse(screen, w, h)
        assertEquals("판매왕123", p.counterpart)
        assertEquals("아이패드 미니 6 팝니다", p.title)
        assertEquals(
            listOf(
                Entry(Entry.Kind.DATE, "2026년 12월 5일"),
                Entry(Entry.Kind.MESSAGE, "안전결제는 안 돼요. 계좌로 보내주세요", "other", "오후 3:12"),
                Entry(Entry.Kind.MESSAGE, "45만원 입금했습니다", "me", "오후 3:20"),
            ),
            p.entries,
        )
    }

    @Test fun attachesTimeBesideTallBubble() {
        val boxes = listOf(
            TextBox("두 줄짜리 긴 말풍선입니다 계좌로 보내주시면 바로 발송해요", 30, 800, 760, 960),
            TextBox("오후 7:11", 780, 850, 890, 890), // 말풍선 가운데 높이의 시간
            TextBox("네", 900, 1000, 1040, 1080),
            TextBox("오후 7:12", 780, 1040, 890, 1080),
        )
        val p = ChatParser.parse(boxes, w, h, bodyTop = 300, bodyBottom = 2100)
        assertEquals(listOf("오후 7:11", "오후 7:12"), p.entries.map { it.time })
        assertEquals(listOf("other", "me"), p.entries.map { it.side })
    }

    /** SM-A908N 번개장터 채팅방 uiautomator 덤프 좌표 그대로 */
    @Test fun bunjangChatRoom() {
        val boxes = listOf(
            TextBox("돌아가기", 26, 89, 131, 194),
            TextBox("번개장터 ￼", 163, 88, 923, 143),
            TextBox("번개장터 공식상점", 163, 154, 949, 195),
            TextBox("개인정보 이용·제공 내역 FAQ", 267, 1425, 656, 1466),
            TextBox("오후 5:13", 87, 1517, 212, 1555),
            TextBox("2026년 12월 12일", 406, 1645, 674, 1686),
            TextBox("고객님은 번개장터의 광고성 앱 푸시 수신에 동의하였습니다.", 87, 1845, 835, 1999),
            TextBox("오후 9:22", 87, 2021, 217, 2059),
        )
        val p = ChatParser.parse(boxes, w, 2400, AppProfile.BUNJANG, bodyTop = 207, bodyBottom = 2107)
        assertEquals("번개장터", p.counterpart)
        assertEquals("번개장터 공식상점", p.title)
        assertEquals(listOf("오후 5:13", null, "오후 9:22"), p.entries.map { it.time })
        assertEquals(Entry.Kind.DATE, p.entries[1].kind)
    }

    @Test fun mergesScrolledScreensWithoutDuplicates() {
        val newest = listOf(m("c", "other"), m("d", "me"), m("e", "other"))
        val older = listOf(Entry(Entry.Kind.DATE, "2026년 12월 5일"), m("a", "other"), m("b", "me"), m("c", "other", "오후 1:00"), m("d", "me"))
        val r = ChatMerger.prepend(newest, older)
        assertEquals(3, r.added)
        assertEquals(listOf("2026년 12월 5일", "a", "b", "c", "d", "e"), r.entries.map { it.text })
        assertEquals("오후 1:00", r.entries[3].time) // 겹친 메시지에 없던 시간 표시를 채운다
        assertEquals(0, ChatMerger.prepend(r.entries, older).added) // 맨 위 도달: 같은 화면
        assertEquals(0, ChatMerger.prepend(r.entries, older.drop(1)).added) // 덜 넘어간 화면: 이미 모은 구간
    }

    /** SM-A908N 번개장터 마네21 채팅방 덤프: 떠 있는 안내 띠, 위에 가려진 상품 카드, [상품상세 보기]는 대화가 아니다 */
    @Test fun bunjangRoomDropsFloatingBannerAndClippedCard() {
        val boxes = listOf(
            TextBox("마네21", 163, 88, 923, 143),
            TextBox("1시간 전 접속", 163, 154, 949, 195),
            TextBox("∙ 상품금액: 50,000원\n∙ 거래방법:\n  ∙ 직거래 가능", 87, 358, 835, 387),
            TextBox("외부 거래 유도 및 사기 감지 시스템 작동 중", 142, 416, 954, 457),
            TextBox("상품상세 보기", 370, 458, 552, 499),
            TextBox("오후 4:16", 87, 550, 213, 588),
            TextBox("네 아직 있어요", 53, 625, 391, 760),
            TextBox("오후 4:17", 412, 711, 536, 749),
            TextBox("구매하고 싶어요", 663, 812, 1027, 947),
            TextBox("오후 4:18", 516, 898, 642, 936),
            TextBox("0.0", 360, 900, 420, 940),
            TextBox("・후기 0", 450, 900, 560, 940),
        )
        val p = ChatParser.parse(boxes, w, 2198, AppProfile.BUNJANG, bodyTop = 355, bodyBottom = 2000)
        assertEquals("마네21", p.counterpart)
        assertEquals(listOf("네 아직 있어요" to "오후 4:17", "구매하고 싶어요" to "오후 4:18"), p.entries.map { it.text to it.time })
        assertEquals(listOf("other", "me"), p.entries.map { it.side })
    }

    /** SM-A908N 당근 미용실머핀왕자 채팅방 덤프 좌표 그대로(화면 높이 2198) */
    @Test fun daangnChatRoom() {
        val boxes = listOf(
            TextBox("미용실머핀왕자", 142, 100, 394, 158),
            TextBox("36.5℃", 421, 113, 501, 147),
            TextBox("역삼1동", 142, 158, 237, 200),
            TextBox("네 판매합니다", 152, 525, 390, 588),
            TextBox("12:57", 437, 565, 514, 609),
            TextBox("12:57", 610, 702, 687, 746),
            TextBox("네고 가능한가여?", 734, 662, 1033, 725),
            TextBox("그러면 8천 500으로 하시죠", 152, 1747, 624, 1810),
            TextBox("12:58", 671, 1787, 748, 1831),
            TextBox("12:58", 747, 1924, 824, 1968),
            TextBox("넵 좋아여", 871, 1884, 1033, 1947),
        )
        val p = ChatParser.parse(boxes, w, 2198, AppProfile.DAANGN, bodyTop = 500, bodyBottom = 2120)
        assertEquals("미용실머핀왕자", p.counterpart)
        assertEquals("역삼1동", p.title)
        assertEquals(
            listOf(Triple("네 판매합니다", "other", "12:57"), Triple("네고 가능한가여?", "me", "12:57"),
                Triple("그러면 8천 500으로 하시죠", "other", "12:58"), Triple("넵 좋아여", "me", "12:58")),
            p.entries.map { Triple(it.text, it.side, it.time) },
        )
    }

    @Test fun mergesWhenOverlapOrderIsSlightlyOff() {
        val newest = listOf(m("card", "other"), m("a", "other"), m("b", "me"), m("c", "other"))
        // 이전 화면: 위로 넘긴 화면인데 끝에 걸친 항목 하나가 겹침 사이에 끼어 순서가 어긋났다
        val older = listOf(m("hi", "me"), m("card", "other"), m("stray", "other"), m("a", "other"), m("b", "me"))
        val r = ChatMerger.prepend(newest, older)
        assertEquals(listOf("hi", "card", "a", "b", "c"), r.entries.map { it.text })
        assertEquals(1, r.added)
    }

    /** 당근 실제 수집: 스크롤 중에 읽힌 맨 위 화면에서 '네 판매합니다'가 날짜보다 위로 읽혀 순서가 어긋났다 */
    @Test fun mergesDaangnTopScreenReadMidScroll() {
        val newest = listOf(m("네 판매합니다", "other"), m("네고 가능한가여?", "me"), m("혹시 간절하신가요?", "other"), m("네", "me"), m("얼마에 원하시죠?", "other"))
        val older = listOf(
            m("네 판매합니다", "other"), Entry(Entry.Kind.DATE, "2026년 12월 7일"), m("지금도 판매하나요?", "me", "12:57"),
            m("네고 가능한가여?", "me"), m("혹시 간절하신가요?", "other"), m("네", "me"),
        )
        val r = ChatMerger.prepend(newest, older)
        assertEquals(
            listOf("2026년 12월 7일", "지금도 판매하나요?", "네 판매합니다", "네고 가능한가여?", "혹시 간절하신가요?", "네", "얼마에 원하시죠?"),
            r.entries.map { it.text },
        )
        assertEquals(2, r.added)
    }

    @Test fun dropsGhostAboveDateButKeepsRealRepeats() {
        val date = Entry(Entry.Kind.DATE, "2026년 12월 7일")
        val ghost = listOf(m("네 판매합니다", "other"), date, m("지금도 판매하나요?", "me", "12:57"), m("네 판매합니다", "other", "12:57"))
        assertEquals(listOf("지금도 판매하나요?", "네 판매합니다"), ChatMerger.toMessages(ghost).map { it.text })
        // 같은 말을 연달아 한 경우(날짜 구분선 없음)는 그대로 둔다
        val repeat = listOf(date, m("네", "me"), m("네", "me", "12:57"))
        assertEquals(2, ChatMerger.toMessages(repeat).size)
    }

    @Test fun carriesDateToFollowingMessages() {
        val msgs = ChatMerger.toMessages(listOf(Entry(Entry.Kind.DATE, "2026년 12월 5일"), m("a", "other"), Entry(Entry.Kind.DATE, "2026년 12월 6일"), m("b", "me")))
        assertEquals(listOf("2026년 12월 5일", "2026년 12월 6일"), msgs.map { it.dateLabel })
        assertEquals(listOf("other", "me"), msgs.map { it.side })
    }

    @Test fun dateLabelFormats() {
        assertEquals("2026년 12월 5일", ChatParser.dateLabel("2026.12.05 (금)"))
        assertEquals("12월 5일 금요일", ChatParser.dateLabel("12월 5일 금요일"))
        assertNull(ChatParser.dateLabel("내일 보내드릴게요"))
    }

    @Test fun masksAccountsAndPhones() {
        assertEquals("국민 123•••-••-••••67 입니다", Masking.mask("국민 123456-01-234567 입니다"))
        val masked = Masking.mask("연락처 010-1234-5678, 계좌 110-123-456789")
        assertFalse(masked.contains("1234-5678"))
        assertFalse(masked.contains("456789"))
        assertTrue(masked.startsWith("연락처 010-"))
    }

    @Test fun voiceIntentRules() {
        assertTrue(IntentRules.isFraudReport("중고거래 사기 당했어"))
        assertTrue(IntentRules.isFraudReport("돈만 받고 잠수탔어요"))
        assertTrue(IntentRules.isFraudReport("입금했는데 연락이 안 돼"))
        assertFalse(IntentRules.isFraudReport("오늘 날씨 어때"))
    }

    private fun m(text: String, side: String, time: String? = null) = Entry(Entry.Kind.MESSAGE, text, side, time)
}
