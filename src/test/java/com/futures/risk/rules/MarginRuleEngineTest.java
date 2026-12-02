package com.futures.risk.rules;

import com.futures.risk.data.ReferenceData;
import com.futures.risk.data.RiskServiceFactory;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarginRuleEngineTest {

    private final MarginRuleEngine engine = RiskServiceFactory.ruleEngine();
    private final LocalDate tradeDate = ReferenceData.TRADE_DATE;

    private MarginRuleContext ctx(Instrument ins, Side side, int lots, int productTotal,
                                  PriceLimitState limitState) {
        MarketSnapshot market = new MarketSnapshot(ins, tradeDate,
                BigDecimal.valueOf(5000), BigDecimal.valueOf(4900), limitState);
        return new MarginRuleContext(ins, market, tradeDate, side, lots, productTotal);
    }

    @Test
    void 无规则命中时取品种基准率并加公司点数() {
        MarginRuleEngine.RateEvaluation ev = engine.evaluate(
                ctx(ReferenceData.JC2702, Side.LONG, 10, 10, PriceLimitState.NORMAL));
        assertEquals(0, new BigDecimal("0.08").compareTo(ev.exchangeRate()));
        assertEquals(0, new BigDecimal("0.10").compareTo(ev.companyRate()));
        assertTrue(ev.hitReasons().isEmpty());
    }

    @Test
    void 多规则同时命中取最大下限且原因全部保留() {
        // JC2701 距最后交易日 43 天不触发交割规则；构造 250 手超仓 + 连续 2 板停板的合成场景
        Instrument nearDelivery = new Instrument(ReferenceData.JC, "JC2612X",
                tradeDate.plusDays(10), new BigDecimal("0.05"),
                ReferenceData.JC2701.limitRule());
        MarginRuleEngine.RateEvaluation ev = engine.evaluate(
                ctx(nearDelivery, Side.LONG, 250, 250, new PriceLimitState(2, Side.LONG)));
        // 交割 ≤15 天档 15% > 超仓档 13% > 扩板第二板 12% > 基准 8%
        assertEquals(0, new BigDecimal("0.15").compareTo(ev.exchangeRate()));
        assertEquals(0, new BigDecimal("0.17").compareTo(ev.companyRate()));
        assertTrue(ev.hitReasons().size() >= 3);
        assertTrue(ev.hitReasons().stream().anyMatch(r -> r.contains("交割月")));
        assertTrue(ev.hitReasons().stream().anyMatch(r -> r.contains("超仓")));
        assertTrue(ev.hitReasons().stream().anyMatch(r -> r.contains("扩板")));
    }

    @Test
    void 评估整组持仓时品种规模按全部合约汇总() {
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.YD2701, new MarketSnapshot(ReferenceData.YD2701, tradeDate,
                        BigDecimal.valueOf(4200), BigDecimal.valueOf(4150), PriceLimitState.NORMAL),
                ReferenceData.YD2705, new MarketSnapshot(ReferenceData.YD2705, tradeDate,
                        BigDecimal.valueOf(4080), BigDecimal.valueOf(4060), PriceLimitState.NORMAL));
        var positions = java.util.List.of(
                new com.futures.risk.domain.Position("t", ReferenceData.YD2701, Side.LONG, 150,
                        BigDecimal.valueOf(4100), tradeDate.minusDays(5)),
                new com.futures.risk.domain.Position("t", ReferenceData.YD2705, Side.SHORT, 150,
                        BigDecimal.valueOf(4100), tradeDate.minusDays(5)));
        var evals = engine.evaluateAll(positions, markets, tradeDate);
        // 品种总规模 300 手 > 200，YD 超仓档 10% 对两腿同时生效
        for (var ev : evals) {
            assertEquals(0, new BigDecimal("0.10").compareTo(ev.exchangeRate()));
        }
    }
}
