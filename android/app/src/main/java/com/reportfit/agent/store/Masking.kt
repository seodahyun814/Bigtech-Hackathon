package com.reportfit.agent.store

/** 검토 화면 미리보기용 마스킹. 계좌번호·전화번호를 앞 3자리와 뒤 2자리만 남긴다(서버 action_plan 과 같은 규칙). */
object Masking {
    private val PHONE = Regex("""(?<!\d)01[016789][-\s.]?\d{3,4}[-\s.]?\d{4}(?!\d)""")
    private val ACCOUNT = Regex("""(?<![\d-])\d{2,6}-\d{2,6}-\d{2,8}(?:-\d{1,6})?(?![\d-])|(?<!\d)\d{10,14}(?!\d)""")

    fun mask(text: String): String = ACCOUNT.replace(PHONE.replace(text) { maskOne(it.value) }) { maskOne(it.value) }

    private fun maskOne(v: String): String {
        val digits = v.count { it.isDigit() }
        if (digits < 6) return v
        var seen = 0
        return v.map { c ->
            if (!c.isDigit()) c else {
                seen++
                if (seen <= 3 || seen > digits - 2) c else '•'
            }
        }.joinToString("")
    }
}
