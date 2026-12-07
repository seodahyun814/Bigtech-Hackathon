package com.reportfit.agent.voice

/**
 * 음성 문장이 '사기 신고' 의도인지 고르는 규칙. 기기 안에서만 판단하고, AI 에 넘기지 않는다.
 * 의도가 맞으면 앱은 동의/안내 화면을 띄울 뿐이고, 수집은 항상 사용자가 버튼을 눌러 시작한다.
 */
object IntentRules {
    private val KEYWORDS = Regex("""사기|속았|돈만\s*받고|잠수|연락이\s*안|입금했는데|안\s*보내|먹튀|신고""")

    fun isFraudReport(text: String): Boolean = KEYWORDS.containsMatchIn(text)
}
