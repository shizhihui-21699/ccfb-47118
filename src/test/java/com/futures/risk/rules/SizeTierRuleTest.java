package com.futures.risk.rules;

import com.futures.risk.data.ReferenceData;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SizeTierRuleTest {

    private final SizeTierRule rule = ReferenceData.jcSizeRule();
    private final LocalDateHolder date = new LocalDateHolder();

    private MarginRuleContext ctx(Instrument ins, int lots, int productTotal) {
        MarketSnapshot market = new MarketSnapshot(ins, date.d,
                BigDecimal.valueOf(70000), BigDecimal.valueOf(69900), PriceLimitState.NORMAL);
        return new MarginRuleContext(ins, market, date.d, Side.LONG, lots, productTotal);
    }

    @Test
    void 未超门槛不命中() {
        assertFalse(rule.evaluate(ctx(ReferenceData.JC2701, 50, 50)).hit());
    }

    @Test
    void 超过第一档按严格大于判定() {
        // 恰好 100 手：不满足 >100
        assertFalse(rule.evaluate(ctx(ReferenceData.JC2701, 100, 100)).hit());
        // 101 手：命中 10% 档
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(ReferenceData.JC2701, 101, 101));
        assertTrue(hit.hit());
        assertEquals(0, new BigDecimal("0.10").compareTo(hit.floor()));
    }

    @Test
    void 跨档取最高下限() {
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(ReferenceData.JC2701, 250, 250));
        assertEquals(0, new BigDecimal("0.13").compareTo(hit.floor()));
        assertTrue(hit.reason().contains("250"));
    }

    @Test
    void 超大户触发最严档() {
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx(ReferenceData.JC2701, 401, 401));
        assertEquals(0, new BigDecimal("0.16").compareTo(hit.floor()));
    }

    @Test
    void 规则按品种隔离() {
        assertFalse(rule.evaluate(ctx(ReferenceData.YD2701, 300, 300)).hit());
    }

    private static final class LocalDateHolder {
        final java.time.LocalDate d = ReferenceData.TRADE_DATE;
    }
}
