package com.reportfit.agent.collect

import android.content.Context
import com.reportfit.agent.BuildConfig

/**
 * 사용자가 말한 한 문장("판매왕123한테 아이패드 사기당했어요")에서 에이전트가 갈 곳을 정한다.
 * - 어느 앱인지: 말에 앱 이름이 있으면 그 앱, 없으면 폰에 깔린 중고거래 앱.
 * - 누구와의 대화인지: '○○한테/에게/이랑' 앞의 이름. 없으면 채팅 목록에서 피해 정황이 보이는 대화를 고른다.
 * 기기 안의 규칙으로만 판단한다(말한 내용을 서버로 보내지 않는다).
 */
data class AgentTarget(val app: AppProfile, val partner: String?) {
    companion object {
        // 음성 인식이 '판매왕 123'처럼 띄어 쓸 수 있어 숫자·영문 꼬리 한 덩어리는 붙여 본다
        private val PARTNER = Regex("""([가-힣A-Za-z0-9_]{2,20}?(?: [0-9A-Za-z_]{1,10})?)\s*(?:님)?\s*(?:한테|에게|이랑|랑)""")
        /** 이름이 아닌 말(사람 이름 자리에 오면 버린다) */
        private val NOT_NAME = setOf(
            "판매자", "구매자", "상대", "상대방", "누구", "어떤사람", "사람", "그사람", "중고거래", "거래", "사기꾼", "사기",
            "당근", "카톡", "카카오톡", "동네마켓", "번개장터", "번장", "번개톡", "크림", "kream", "KREAM",
        )

        fun from(context: Context, text: String?): AgentTarget? {
            val pm = context.packageManager
            val app = appFrom(text.orEmpty(), BuildConfig.DEBUG) { pm.getLaunchIntentForPackage(it.packageName) != null } ?: return null
            return AgentTarget(app, partnerFrom(text.orEmpty()))
        }

        fun partnerFrom(text: String): String? = PARTNER.findAll(text)
            .map { it.groupValues[1].removeSuffix("님") }
            .firstOrNull { it.replace(" ", "") !in NOT_NAME && it.any { c -> c.isLetterOrDigit() } }

        /** 말에 나온 앱. 없으면 null (기기 확인 없이 단위 테스트할 수 있게 나눴다) */
        fun namedApp(text: String, debug: Boolean): AppProfile? =
            AppProfile.ALL.filter { debug || it != AppProfile.TESTCHAT }
                .firstOrNull { p -> p.spoken?.containsMatchIn(text) == true }

        internal fun appFrom(text: String, debug: Boolean, installed: (AppProfile) -> Boolean): AppProfile? {
            val named = namedApp(text, debug)
            if (named != null) return named.takeIf(installed)
            // 앱 이름을 말하지 않았으면 깔려 있는 중고거래 앱(채팅이 있는 앱 먼저) → 카카오톡 순으로 고른다.
            // 디버그 빌드는 시연용 동네마켓을 먼저 고른다(당근은 에뮬레이터에서 보안 검사로 실행되지 않음).
            return buildList {
                if (debug) add(AppProfile.TESTCHAT)
                add(AppProfile.DAANGN)
                add(AppProfile.BUNJANG)
                add(AppProfile.KAKAO)
            }.firstOrNull(installed)
        }
    }
}
