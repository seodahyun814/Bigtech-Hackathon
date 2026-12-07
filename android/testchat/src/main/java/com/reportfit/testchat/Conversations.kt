package com.reportfit.testchat

/**
 * 동네마켓(시연용 가짜 중고거래 앱)의 대화 목록. 사람·물건·계좌·전화번호는 모두 지어낸 값이다.
 * 판매왕123 대화만 사기 시나리오이고, 나머지는 에이전트가 '그 상대의 채팅방만' 골라 들어가는지 보여 주는 평범한 대화다.
 */
sealed interface Row
data class DateRow(val label: String) : Row
data class Msg(val me: Boolean, val text: String, val time: String) : Row

data class Conversation(
    val partner: String,
    val item: String,
    val price: String,
    val when_: String,
    val scam: Boolean,
    val rows: List<Row>,
) {
    /** 목록에 보이는 마지막 메시지 */
    val preview get() = (rows.lastOrNull { it is Msg } as? Msg)?.text.orEmpty()
}

object Conversations {
    val all = listOf(
        Conversation("자전거타는곰", "하이브리드 자전거 700C", "120,000원", "12월 6일", false, listOf(
            DateRow("2026년 12월 6일 토요일"),
            Msg(true, "자전거 아직 있나요?", "오후 1:20"),
            Msg(false, "네 있어요! 내일 오후에 둔산동 마트 앞 괜찮으세요?", "오후 1:24"),
            Msg(true, "좋아요 3시에 뵐게요", "오후 1:25"),
            Msg(false, "네 내일 뵐게요", "오후 1:26"),
        )),
        Conversation("판매왕123", "아이패드 미니 6세대 64GB", "450,000원", "12월 6일", true, listOf(
            DateRow("2026년 12월 4일 목요일"),
            Msg(false, "안녕하세요 아이패드 미니 6 구매 문의 주셨죠?", "오후 7:02"),
            Msg(true, "네 아직 판매 중인가요?", "오후 7:03"),
            Msg(false, "네 판매 중이에요. 사용감 거의 없고 박스 풀구성입니다", "오후 7:03"),
            Msg(true, "배터리 성능은 어느 정도인가요?", "오후 7:05"),
            Msg(false, "93%입니다. 케이스 끼워서 써서 흠집 없어요", "오후 7:06"),
            Msg(true, "직거래 가능할까요? 저는 수원이에요", "오후 7:08"),
            Msg(false, "제가 지방이라 직거래는 어렵고 택배로 보내드려요", "오후 7:09"),
            Msg(true, "그럼 안전결제로 할게요", "오후 7:10"),
            Msg(false, "안전결제는 수수료 때문에 안 돼요. 계좌로 보내주시면 바로 발송해요", "오후 7:11"),
            Msg(false, "다른 분도 연락 와서 오늘 입금하시는 분께 드리려고요", "오후 7:11"),
            Msg(true, "음 조금 불안한데요", "오후 7:13"),
            Msg(false, "걱정되시면 제 신분증 사진 보내드릴게요. 거래 많이 해봤어요", "오후 7:14"),
            Msg(true, "알겠습니다. 가격은 45만원 맞죠?", "오후 7:16"),
            Msg(false, "네 45만원이요. 국민 123456-01-234567 예금주 김판매 입니다", "오후 7:17"),
            Msg(false, "연락처는 010-1234-5678 이에요", "오후 7:17"),
            Msg(true, "45만원 입금했습니다", "오후 7:25"),
            Msg(true, "입금자명 이구매 입니다", "오후 7:25"),
            Msg(false, "확인했습니다. 내일 오전에 편의점 택배로 보낼게요", "오후 7:31"),
            Msg(true, "송장번호 꼭 보내주세요", "오후 7:32"),
            Msg(false, "네네", "오후 7:32"),
            DateRow("2026년 12월 5일 금요일"),
            Msg(true, "안녕하세요 발송하셨나요?", "오후 1:10"),
            Msg(true, "송장번호 부탁드려요", "오후 3:42"),
            Msg(false, "오늘 바빠서 내일 보내드릴게요", "오후 6:20"),
            Msg(true, "어제 오전에 보내주신다고 하셨잖아요", "오후 6:21"),
            Msg(true, "그럼 내일은 꼭 보내주세요", "오후 6:22"),
            DateRow("2026년 12월 6일 토요일"),
            Msg(true, "오늘 발송하시는 거 맞죠?", "오전 10:05"),
            Msg(true, "전화도 안 받으시네요", "오후 2:30"),
            Msg(true, "답장 없으시면 환불해 주세요", "오후 5:12"),
            Msg(true, "계속 연락이 안 되면 신고하겠습니다", "오후 9:40"),
        )),
        Conversation("책읽는하루", "해리포터 전집 7권", "35,000원", "12월 3일", false, listOf(
            DateRow("2026년 12월 3일 수요일"),
            Msg(false, "직거래 감사했습니다 :)", "오후 8:02"),
            Msg(true, "책 상태 너무 좋네요. 감사합니다 잘 볼게요", "오후 8:10"),
        )),
        Conversation("이웃집토토", "에어프라이어 5.5L", "무료나눔", "11월 29일", false, listOf(
            DateRow("2026년 11월 29일 토요일"),
            Msg(true, "나눔 받을 수 있을까요?", "오전 11:02"),
            Msg(false, "네 문 앞에 두었어요. 가져가세요~", "오전 11:30"),
            Msg(true, "잘 받았습니다! 감사해요", "오후 12:15"),
        )),
    )

    fun find(partner: String?) = all.firstOrNull { it.partner == partner } ?: all.first { it.scam }
}
