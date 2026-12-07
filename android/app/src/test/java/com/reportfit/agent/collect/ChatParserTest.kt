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
