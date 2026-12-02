package com.futures.risk.liquidation;

import com.futures.risk.data.DemoData;
import com.futures.risk.data.ReferenceData;
import com.futures.risk.data.RiskServiceFactory;
import com.futures.risk.domain.ClientAccount;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;
import com.futures.risk.m2m.AccountSnapshot;
import com.futures.risk.m2m.RiskAssessmentService;
import com.futures.risk.m2m.RiskStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidationServiceTest {

    private final RiskAssessmentService assessment = RiskServiceFactory.assessmentService();
    private final LocalDate d = ReferenceData.TRADE_DATE;

    private LiquidationService service(LiquidationConfig config) {
        return RiskServiceFactory.liquidationService(config, BigDecimal.ONE);
    }

    @Test
    void 达标客户不需要强平() {
        ClientAccount account = DemoData.c001Normal();
        AccountSnapshot snapshot = assessment.assess(account, DemoData.markets(), d);
        LiquidationPlan plan = service(LiquidationConfig.defaultConfig())
                .plan(account, snapshot, DemoData.markets(), d);
        assertTrue(plan.steps().isEmpty());
        assertEquals(RiskStatus.NORMAL, plan.status());
    }

    @Test
    void 强平逐手释放保证金直到权益恢复且每步都重新核算() {
        ClientAccount account = DemoData.c002Oversized();
        AccountSnapshot snapshot = assessment.assess(account, DemoData.markets(), d);
        LiquidationPlan plan = service(LiquidationConfig.defaultConfig())
                .plan(account, snapshot, DemoData.markets(), d);

        assertTrue(plan.recovered());
        assertEquals(50, plan.totalLotsClosed());
        // 最后一步平仓后权益 ≥ 维持标准
        LiquidationStep last = plan.steps().get(plan.steps().size() - 1);
        assertTrue(last.equityAfter().compareTo(last.maintenanceAfter()) >= 0);
        // 倒数第二步尚未恢复（证明不是一次性粗算）
        LiquidationStep beforeLast = plan.steps().get(plan.steps().size() - 2);
        assertTrue(beforeLast.equityAfter().compareTo(beforeLast.maintenanceAfter()) < 0);
        // 第 50 手平掉后规模降到 200 手，退出 >200 超仓档，保证金出现阶跃：
        // 最后一步的交易所占用 = 70800×5×200×8% = 7,080,000（8% 基准率）
        assertEquals(0, new BigDecimal("7080000.00")
                .compareTo(last.exchangeMarginAfter()));
    }

    @Test
    void 保守成交价口径下需要平更多手甚至穿仓() {
        ClientAccount account = DemoData.c002Oversized();
        AccountSnapshot snapshot = assessment.assess(account, DemoData.markets(), d);

        LiquidationPlan normal = service(LiquidationConfig.defaultConfig())
                .plan(account, snapshot, DemoData.markets(), d);
        LiquidationPlan conservative = service(LiquidationConfig.conservative())
                .plan(account, snapshot, DemoData.markets(), d);

        assertTrue(conservative.totalLotsClosed() >= normal.totalLotsClosed());
        // 保守口径每一步都产生实际亏损（最不利停板价偏离结算价）
        for (LiquidationStep st : conservative.steps()) {
            assertTrue(st.realizedPnl().signum() < 0);
        }
    }

    @Test
    void 资不抵债场景全部平完权益为负() {
        ClientAccount account = DemoData.c005Insolvent();
        AccountSnapshot snapshot = assessment.assess(account, DemoData.markets(), d);
        LiquidationPlan plan = service(LiquidationConfig.conservative())
                .plan(account, snapshot, DemoData.markets(), d);

        assertEquals(RiskStatus.INSOLVENT, plan.status());
        assertFalse(plan.recovered());
        // 8 手全部平完，维持标准归零，权益仍为负
        assertEquals(8, plan.totalLotsClosed());
        assertEquals(0, BigDecimal.ZERO.compareTo(plan.finalMaintenance()));
        assertTrue(plan.finalEquity().signum() < 0);
    }

    @Test
    void 浮亏腿优先被选中平仓() {
        // 两条同品种不同月的腿：TC2703 多头浮亏、TC2612 空头浮盈（均按昨结算对比今结算）
        Instrument losing = ReferenceData.TC2703;
        Instrument winning = ReferenceData.TC2612;
        Map<Instrument, MarketSnapshot> markets = Map.of(
                losing, new MarketSnapshot(losing, d, BigDecimal.valueOf(4800),
                        BigDecimal.valueOf(5000), PriceLimitState.NORMAL),
                winning, new MarketSnapshot(winning, d, BigDecimal.valueOf(5100),
                        BigDecimal.valueOf(5000), new PriceLimitState(2, Side.LONG)));
        Position losingLong = new Position("t", losing, Side.LONG, 3,
                BigDecimal.valueOf(4900), d.minusDays(5));
        Position winningShort = new Position("t", winning, Side.SHORT, 3,
                BigDecimal.valueOf(5200), d.minusDays(5));
        // 权益压到维持标准以下，强制进入强平流程
        ClientAccount account = ClientAccount.builder("t").prevEquity(20_000)
                .addPosition(losingLong).addPosition(winningShort).build();
        AccountSnapshot snapshot = assessment.assess(account, markets, d);
        assertEquals(RiskStatus.FORCE_LIQUIDATION, snapshot.status());

        LiquidationConfig cfg = new LiquidationConfig(
                FillPricePolicy.settlementPrice(), BigDecimal.ONE, true, true, true);
        LiquidationPlan plan = service(cfg).plan(account, snapshot, markets, d);
        // 第一刀必须砍在浮亏的 TC2703 多头（单手浮亏 (4800−5000)×20 = −4000）
        assertEquals("TC2703", plan.steps().get(0).contractCode());
        assertEquals(Side.LONG, plan.steps().get(0).side());
    }
}
