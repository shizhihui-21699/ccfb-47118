package com.futures.risk;

import com.futures.risk.data.ReferenceData;
import com.futures.risk.data.RiskServiceFactory;
import com.futures.risk.domain.ClientAccount;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;
import com.futures.risk.liquidation.LiquidationConfig;
import com.futures.risk.liquidation.LiquidationPlan;
import com.futures.risk.liquidation.LiquidationService;
import com.futures.risk.liquidation.LiquidationStep;
import com.futures.risk.m2m.AccountSnapshot;
import com.futures.risk.m2m.RiskAssessmentService;
import com.futures.risk.m2m.RiskStatus;
import com.futures.risk.rules.MarginRuleEngine;
import com.futures.risk.rules.MarginRuleContext;
import com.futures.risk.rules.MarginRuleEngine.RateEvaluation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 端到端集成测试：一个场景同时覆盖交割月提保、超仓加收、连续停板扩板、跨月对锁与强平恢复。
 */
class EndToEndRiskFlowTest {

    private final LocalDate d = ReferenceData.TRADE_DATE;
    private final MarginRuleEngine engine = RiskServiceFactory.ruleEngine();
    private final RiskAssessmentService assessment = RiskServiceFactory.assessmentService();

    @Test
    void 四规则叠加与强平恢复全链路() {
        // 临近交割（10 天）的合成 JC 合约，挂真实扩板规则
        Instrument near = new Instrument(ReferenceData.JC, "JC2612E",
                d.plusDays(10), new BigDecimal("0.05"), ReferenceData.JC2701.limitRule());
        Instrument far = ReferenceData.JC2702;

        Map<Instrument, MarketSnapshot> markets = Map.of(
                near, new MarketSnapshot(near, d, BigDecimal.valueOf(71000),
                        BigDecimal.valueOf(70000), new PriceLimitState(2, Side.LONG)),
                far, new MarketSnapshot(far, d, BigDecimal.valueOf(71200),
                        BigDecimal.valueOf(70500), PriceLimitState.NORMAL));

        // 近月多 220 手（超 >200 档）+ 远月空 60 手（跨月部分对锁）
        List<Position> positions = List.of(
                new Position("e2e", near, Side.LONG, 220, BigDecimal.valueOf(69000), d.minusDays(8)),
                new Position("e2e", far, Side.SHORT, 60, BigDecimal.valueOf(72000), d.minusDays(8)));

        // --- 规则合成：交割 ≤15 天档 15% 胜出（高于超仓 13%、扩板二板 12%、基准 8%）---
        RateEvaluation nearEv = engine.evaluate(new MarginRuleContext(
                near, markets.get(near), d, Side.LONG, 220, 280));
        assertEquals(0, new BigDecimal("0.15").compareTo(nearEv.exchangeRate()));
        assertEquals(0, new BigDecimal("0.17").compareTo(nearEv.companyRate()));
        assertEquals(0, new BigDecimal("0.09").compareTo(nearEv.nextLimitRatio()));
        // 远月不受交割规则影响，但受品种规模 280 手的超仓档（13%）约束
        RateEvaluation farEv = engine.evaluate(new MarginRuleContext(
                far, markets.get(far), d, Side.SHORT, 60, 280));
        assertEquals(0, new BigDecimal("0.13").compareTo(farEv.exchangeRate()));

        // --- 账户评估：权益压到维持标准以下触发强平 ---
        ClientAccount account = ClientAccount.builder("e2e").name("端到端客户")
                .prevEquity(9_000_000)
                .addPosition(positions.get(0))
                .addPosition(positions.get(1))
                .build();
        AccountSnapshot snapshot = assessment.assess(account, markets, d);
        assertEquals(RiskStatus.FORCE_LIQUIDATION, snapshot.status());

        // --- 对锁净收已生效：60 手跨月配对，豁免远月空头腿保证金 ---
        assertEquals(60, snapshot.marginReport().nettings().get("JC").pairedLots());

        // --- 强平：逐步重算，最终恢复；过程中必然跨越超仓档退出（280→200 手）---
        LiquidationService liq = RiskServiceFactory.liquidationService(
                LiquidationConfig.defaultConfig(), BigDecimal.ONE);
        LiquidationPlan plan = liq.plan(account, snapshot, markets, d);
        assertTrue(plan.recovered());
        boolean sawStepDown = false;
        BigDecimal prevOccupied = null;
        for (LiquidationStep st : plan.steps()) {
            if (prevOccupied != null
                    && st.exchangeMarginAfter().compareTo(prevOccupied) < 0) {
                sawStepDown = true;
            }
            prevOccupied = st.exchangeMarginAfter();
        }
        assertTrue(sawStepDown, "强平过程中应观察到保证金占用随平仓下降");
        // 最后一步满足恢复条件
        LiquidationStep last = plan.steps().get(plan.steps().size() - 1);
        assertTrue(last.equityAfter().compareTo(last.maintenanceAfter()) >= 0);
    }
}
