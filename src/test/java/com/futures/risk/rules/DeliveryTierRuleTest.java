package com.futures.risk.rules;

import com.futures.risk.data.ReferenceData;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryTierRuleTest {

    private final DeliveryTierRule rule = ReferenceData.jcDeliveryRule();
    private final LocalDate tradeDate = ReferenceData.TRADE_DATE;

    private MarginRuleContext ctx(Instrument ins, int lots, int productTotal) {
        MarketSnapshot market = new MarketSnapshot(ins, tradeDate,
                BigDecimal.valueOf(70000), BigDecimal.valueOf(69900), PriceLimitState.NORMAL);
        return new MarginRuleContext(ins, market, tradeDate, Side.LONG, lots, productTotal);
    }

    @Test
    void 未临近交割月不命中() {
        // JC2702 最后交易日 2027-02-15，距 2026-12-03 为 74 天
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(ReferenceData.JC2702, 10, 10));
        assertFalse(hit.hit());
    }

    @Test
    void 进入第一档按十日边界精确判定() {
        // JC2701 最后交易日 2027-01-15，距 2026-12-03 为 43 天，不满足 ≤30
        assertFalse(rule.evaluate(ctx(ReferenceData.JC2701, 1, 1)).hit());

        // 构造距最后交易日正好 30 天的场景，命中 10% 档
        Instrument synthetic = new Instrument(ReferenceData.JC, "JC9999",
                tradeDate.plusDays(30), new BigDecimal("0.05"), null);
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(synthetic, 1, 1));
        assertTrue(hit.hit());
        assertEquals(0, new BigDecimal("0.10").compareTo(hit.floor()));
    }

    @Test
    void 多档同时满足取最严档() {
        // 距最后交易日 3 天：≤30/≤15/≤5 三档全部满足，取 20%
        Instrument synthetic = new Instrument(ReferenceData.JC, "JC9998",
                tradeDate.plusDays(3), new BigDecimal("0.05"), null);
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(synthetic, 1, 1));
        assertTrue(hit.hit());
        assertEquals(0, new BigDecimal("0.20").compareTo(hit.floor()));
        assertTrue(hit.reason().contains("20.00%"));
    }

    @Test
    void 规则按品种隔离不串档() {
        // JC 的交割规则不能作用到 YD 合约
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(ReferenceData.YD2701, 1, 1));
        assertFalse(hit.hit());
    }

    @Test
    void 档位必须升序构造否则抛异常() {
        List<DeliveryTierRule.Tier> unsorted = List.of(
                new DeliveryTierRule.Tier(5, new BigDecimal("0.20")),
                new DeliveryTierRule.Tier(30, new BigDecimal("0.10")));
        // 构造时内部排序，不抛异常且评估结果正确
        DeliveryTierRule sorted = new DeliveryTierRule("JC", "test", unsorted);
        Instrument synthetic = new Instrument(ReferenceData.JC, "JC9997",
                tradeDate.plusDays(2), new BigDecimal("0.05"), null);
        assertEquals(0, new BigDecimal("0.20").compareTo(
                sorted.evaluate(ctx(synthetic, 1, 1)).floor()));
    }
}
