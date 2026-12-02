package com.futures.risk.m2m;

import com.futures.risk.data.ReferenceData;
import com.futures.risk.domain.ClosedTrade;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarkToMarketServiceTest {

    private final MarkToMarketService mtm = new MarkToMarketService();
    private final LocalDate d = ReferenceData.TRADE_DATE;

    private MarketSnapshot market(Instrument ins, double settle, double prev) {
        return new MarketSnapshot(ins, d, BigDecimal.valueOf(settle),
                BigDecimal.valueOf(prev), PriceLimitState.NORMAL);
    }

    @Test
    void 历史仓多头按今结算减昨结算盯市() {
        // (70800 − 70000) × 5 × 10 手 = 40,000
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.JC2701, market(ReferenceData.JC2701, 70800, 70000));
        Position p = new Position("t", ReferenceData.JC2701, Side.LONG, 10,
                BigDecimal.valueOf(69000), d.minusDays(10));
        MarkToMarketService.MtmResult r = mtm.evaluate(List.of(p), markets, d);
        assertEquals(0, new BigDecimal("40000.00").compareTo(r.floatingPnl()));
        assertEquals(10, r.details().get(0).historyLots());
        assertEquals(0, r.details().get(0).todayLots());
    }

    @Test
    void 历史仓空头盈亏方向相反() {
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.JC2701, market(ReferenceData.JC2701, 70800, 70000));
        Position p = new Position("t", ReferenceData.JC2701, Side.SHORT, 10,
                BigDecimal.valueOf(71500), d.minusDays(10));
        MarkToMarketService.MtmResult r = mtm.evaluate(List.of(p), markets, d);
        assertEquals(0, new BigDecimal("-40000.00").compareTo(r.floatingPnl()));
    }

    @Test
    void 今日新开仓按今结算减开仓价盯市() {
        // (4200 − 4180) × 10 × 5 手 = 1,000
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.YD2701, market(ReferenceData.YD2701, 4200, 4150));
        Position p = new Position("t", ReferenceData.YD2701, Side.LONG, 5,
                BigDecimal.valueOf(4180), d);
        MarkToMarketService.MtmResult r = mtm.evaluate(List.of(p), markets, d);
        assertEquals(0, new BigDecimal("1000.00").compareTo(r.floatingPnl()));
        assertEquals(5, r.details().get(0).todayLots());
    }

    @Test
    void 平仓盈亏与费用计算正确() {
        ClosedTrade win = new ClosedTrade(ReferenceData.JC2701, Side.LONG, 2,
                BigDecimal.valueOf(70000), BigDecimal.valueOf(70800), d);
        // (70800−70000)×5×2 = 8,000
        assertEquals(0, new BigDecimal("8000.00").compareTo(mtm.realizedPnl(List.of(win))));
        // 手续费 30 元/手 × 2 = 60
        assertEquals(0, new BigDecimal("60.00").compareTo(
                mtm.feesOf(List.of(win), List.of())));

        ClosedTrade lossShort = new ClosedTrade(ReferenceData.JC2701, Side.SHORT, 1,
                BigDecimal.valueOf(70000), BigDecimal.valueOf(70500), d);
        // 空头：(70000−70500)×5 = -2,500
        assertEquals(0, new BigDecimal("-2500.00").compareTo(
                mtm.realizedPnl(List.of(lossShort))));
    }
}
