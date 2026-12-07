package com.reportfit.agent.voice

/**
 * 음성 문장이 '사기 신고' 의도인지 고르는 규칙. 기기 안에서만 판단하고, AI 에 넘기지 않는다.
 * 의도가 맞으면 사건을 만들고, 말에서 앱·상대를 알 수 있으면 에이전트가 그 대화만 찾아 모은다(collect/AgentRunner).
 */
object IntentRules {
    private val KEYWORDS = Regex("""사기|속았|돈만\s*받고|잠수|연락이\s*안|입금했는데|안\s*보내|먹튀|신고""")

    fun isFraudReport(text: String): Boolean = KEYWORDS.containsMatchIn(text)
}
