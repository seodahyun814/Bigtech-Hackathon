package com.reportfit.agent.collect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentTargetTest {
    @Test fun nameBeforeHante() = assertEquals("판매왕123", AgentTarget.partnerFrom("판매왕123한테 아이패드 사기당했어요"))
    @Test fun nameWithNim() = assertEquals("판매왕123", AgentTarget.partnerFrom("판매왕123님한테 돈 보냈는데 연락이 안 돼요"))
    @Test fun spacedByVoice() = assertEquals("판매왕 123", AgentTarget.partnerFrom("판매왕 123한테 사기당했어요"))
    @Test fun egeAndIrang() {
        assertEquals("자전거곰", AgentTarget.partnerFrom("자전거곰에게 45만원 보냈어요"))
        assertEquals("판매왕123", AgentTarget.partnerFrom("당근에서 판매왕123이랑 거래했는데 잠수탔어요"))
    }
    @Test fun roleWordsAreNotNames() {
        assertNull(AgentTarget.partnerFrom("판매자한테 사기당했어요"))
        assertNull(AgentTarget.partnerFrom("중고거래 사기 당했어요"))
        assertNull(AgentTarget.partnerFrom("돈 보냈는데 연락이 안 돼요"))
    }
}
