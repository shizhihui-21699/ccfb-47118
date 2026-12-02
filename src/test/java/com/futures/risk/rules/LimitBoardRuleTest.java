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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LimitBoardRuleTest {

    private final LimitBoardRule rule = new LimitBoardRule();
    private final LocalDate tradeDate = ReferenceData.TRADE_DATE;

    private MarginRuleContext ctx(Instrument ins, PriceLimitState state) {
        MarketSnapshot market = new MarketSnapshot(ins, tradeDate,
                BigDecimal.valueOf(5000), BigDecimal.valueOf(4900), state);
        return new MarginRuleContext(ins, market, tradeDate, Side.LONG, 5, 5);
    }

    @Test
    void 未封板不命中且次日板幅为基准值() {
        MarginRuleContext c = ctx(ReferenceData.TC2612, PriceLimitState.NORMAL);
        assertFalse(rule.evaluate(c).hit());
        assertEquals(0, new BigDecimal("0.06").compareTo(rule.nextLimitRatio(c)));
    }

    @Test
    void 连续两日涨停命中第二板提保并扩板() {
        MarginRuleContext c = ctx(ReferenceData.TC2612, new PriceLimitState(2, Side.LONG));
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(c);
        assertTrue(hit.hit());
        assertEquals(0, new BigDecimal("0.11").compareTo(hit.floor()));
        // 次日涨跌幅扩到 ±10%
        assertEquals(0, new BigDecimal("0.10").compareTo(rule.nextLimitRatio(c)));
        assertTrue(hit.reason().contains("连续2日涨停"));
    }

    @Test
    void 第三板取最严档() {
        MarginRuleContext c = ctx(ReferenceData.JC2701, new PriceLimitState(3, Side.SHORT));
        MarginAdjustmentRule.RuleHit hit = rule.evaluate(c);
        assertEquals(0, new BigDecimal("0.14").compareTo(hit.floor()));
        assertEquals(0, new BigDecimal("0.11").compareTo(rule.nextLimitRatio(c)));
        assertTrue(hit.reason().contains("跌停"));
    }

    @Test
    void 带方向偏好的规则只在匹配方向命中() {
        com.futures.risk.domain.LimitRule biased = new com.futures.risk.domain.LimitRule(
                Side.LONG,
                List.of(new com.futures.risk.domain.LimitRule.Tier(
                        1, new BigDecimal("0.08"), new BigDecimal("0.10"))));
        Instrument ins = new Instrument(ReferenceData.TC, "TC8888",
                tradeDate.plusDays(30), new BigDecimal("0.06"), biased);
        MarketSnapshot downMarket = new MarketSnapshot(ins, tradeDate,
                BigDecimal.valueOf(5000), BigDecimal.valueOf(4900),
                new PriceLimitState(1, Side.SHORT));
        MarginRuleContext downCtx = new MarginRuleContext(
                ins, downMarket, tradeDate, Side.SHORT, 1, 1);
        assertNull(biased.tierFor(1, Side.SHORT));
        assertFalse(rule.evaluate(downCtx).hit());
    }

    @Test
    void 合约未挂扩板规则时安全跳过() {
        Instrument noRule = new Instrument(ReferenceData.TC, "TC7777",
                tradeDate.plusDays(30), new BigDecimal("0.06"), null);
        MarginRuleContext c = ctx(noRule, new PriceLimitState(2, Side.LONG));
        assertFalse(rule.evaluate(c).hit());
        assertEquals(0, new BigDecimal("0.06").compareTo(rule.nextLimitRatio(c)));
    }
}
