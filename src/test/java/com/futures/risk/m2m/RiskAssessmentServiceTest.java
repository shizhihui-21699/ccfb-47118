package com.futures.risk.m2m;

import com.futures.risk.data.DemoData;
import com.futures.risk.data.RiskServiceFactory;
import com.futures.risk.domain.ClientAccount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RiskAssessmentServiceTest {

    private final RiskAssessmentService assessment = RiskServiceFactory.assessmentService();

    private AccountSnapshot assess(ClientAccount account) {
        return assessment.assess(account, DemoData.markets(), DemoData.TRADE_DATE);
    }

    @Test
    void 六类演示场景的风险分级符合预期() {
        assertEquals(RiskStatus.NORMAL, assess(DemoData.c001Normal()).status());
        assertEquals(RiskStatus.FORCE_LIQUIDATION, assess(DemoData.c002Oversized()).status());
        assertEquals(RiskStatus.NORMAL, assess(DemoData.c003Locked()).status());
        assertEquals(RiskStatus.FORCE_LIQUIDATION, assess(DemoData.c004ForceLiquidation()).status());
        assertEquals(RiskStatus.FORCE_LIQUIDATION, assess(DemoData.c005Insolvent()).status());
        assertEquals(RiskStatus.MARGIN_CALL, assess(DemoData.c006MarginCall()).status());
    }

    @Test
    void 追保场景风险度超百分百但权益高于维持标准() {
        AccountSnapshot s = assess(DemoData.c006MarginCall());
        assertTrue(s.riskRatio().compareTo(java.math.BigDecimal.ONE) > 0);
        assertTrue(s.equity().compareTo(s.maintenanceMargin()) >= 0);
    }

    @Test
    void 对锁大户的维持保证金按净收后交易所口径() {
        AccountSnapshot s = assess(DemoData.c003Locked());
        // 净收后交易所占用 1,638,000，维持系数 1.0
        assertEquals(0, new java.math.BigDecimal("1638000.00")
                .compareTo(s.maintenanceMargin()));
        // 公司占用 1,890,000
        assertEquals(0, new java.math.BigDecimal("1890000.00")
                .compareTo(s.marginReport().companyMarginOccupied()));
    }

    @Test
    void 权益恒等式成立() {
        for (ClientAccount account : DemoData.allAccounts()) {
            AccountSnapshot s = assess(account);
            java.math.BigDecimal expected = s.prevEquity()
                    .add(s.realizedPnl())
                    .add(s.floatingPnl())
                    .subtract(s.fees());
            assertEquals(0, expected.compareTo(s.equity()),
                    () -> account.clientId() + " 权益恒等式不成立");
        }
    }
}
