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
    @Test fun namedApps() {
        assertEquals(AppProfile.BUNJANG, AgentTarget.namedApp("번개장터에서 판매왕123한테 사기당했어요", debug = false))
        assertEquals(AppProfile.BUNJANG, AgentTarget.namedApp("번장 거래하다 잠수탔어요", debug = false))
        assertEquals(AppProfile.KREAM, AgentTarget.namedApp("크림에서 산 신발이 가품이에요", debug = false))
        assertEquals(AppProfile.KREAM, AgentTarget.namedApp("KREAM 거래 사기", debug = false))
        assertEquals(AppProfile.DAANGN, AgentTarget.namedApp("당근에서 사기당했어요", debug = false))
        assertEquals(AppProfile.TESTCHAT, AgentTarget.namedApp("동네마켓에서 사기", debug = true))
        assertNull(AgentTarget.namedApp("동네마켓에서 사기", debug = false))
        // 물건 이름 속 '크림'은 KREAM 이 아니다
        assertNull(AgentTarget.namedApp("핸드크림 보냈는데 돈을 안 줘요", debug = false))
    }
    @Test fun appFallbackPrefersChatApps() {
        val installed = setOf(AppProfile.KREAM, AppProfile.BUNJANG)
        assertEquals(AppProfile.BUNJANG, AgentTarget.appFrom("중고거래 사기 당했어요", false) { it in installed })
        assertNull(AgentTarget.appFrom("당근에서 사기", false) { it in installed }) // 말한 앱이 없으면 다른 앱으로 가지 않는다
    }
    @Test fun appNamesAreNotPartners() {
        assertNull(AgentTarget.partnerFrom("번개장터랑 거래했는데 사기당했어요"))
        assertEquals("판매왕123", AgentTarget.partnerFrom("번개장터에서 판매왕123한테 사기당했어요"))
    }
    @Test fun roleWordsAreNotNames() {
        assertNull(AgentTarget.partnerFrom("판매자한테 사기당했어요"))
        assertNull(AgentTarget.partnerFrom("중고거래 사기 당했어요"))
        assertNull(AgentTarget.partnerFrom("돈 보냈는데 연락이 안 돼요"))
    }
}
