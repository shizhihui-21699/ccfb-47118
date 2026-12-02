package com.futures.risk.margin;

import com.futures.risk.data.ReferenceData;
import com.futures.risk.data.RiskServiceFactory;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarginServiceTest {

    private final MarginService service = RiskServiceFactory.marginService();
    private final LocalDate d = ReferenceData.TRADE_DATE;

    private MarketSnapshot market(Instrument ins, double settle, double prev) {
        return new MarketSnapshot(ins, d, BigDecimal.valueOf(settle),
                BigDecimal.valueOf(prev), PriceLimitState.NORMAL);
    }

    private Position pos(Instrument ins, Side side, int lots, double open) {
        return new Position("t", ins, side, lots, BigDecimal.valueOf(open), d.minusDays(5));
    }

    @Test
    void 单腿全额保证金按结算价乘数率手数计算() {
        // JC2701：70800 × 5 × 10手 × 8% = 283,200（交易所）；公司 10% = 354,000
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.JC2701, market(ReferenceData.JC2701, 70800, 70000));
        MarginReport report = service.calculate(
                List.of(pos(ReferenceData.JC2701, Side.LONG, 10, 70000)), markets, d);

        assertEquals(0, new BigDecimal("283200.00").compareTo(report.exchangeMarginOccupied()));
        assertEquals(0, new BigDecimal("354000.00").compareTo(report.companyMarginOccupied()));
        assertTrue(report.nettings().isEmpty());
    }

    @Test
    void 同品种跨月等额对锁按单手保证金高者单边收取() {
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.JC2701, market(ReferenceData.JC2701, 70800, 70000),
                ReferenceData.JC2702, market(ReferenceData.JC2702, 71200, 70500));
        MarginReport report = service.calculate(List.of(
                pos(ReferenceData.JC2701, Side.LONG, 20, 70000),
                pos(ReferenceData.JC2702, Side.SHORT, 20, 71500)), markets, d);

        // 全额：交易所 566,400 + 569,600 = 1,136,000；对锁后只收较高的空头腿 569,600
        assertEquals(0, new BigDecimal("1136000.00").compareTo(report.grossExchangeMargin()));
        assertEquals(0, new BigDecimal("569600.00").compareTo(report.exchangeMarginOccupied()));
        // 豁免的正是较低的多头腿
        LockedNetting n = report.nettings().get("JC");
        assertEquals(20, n.pairedLots());
        assertEquals(0, new BigDecimal("566400.00").compareTo(n.exchangeSaving()));
        assertEquals(Side.SHORT, n.pairDetails().get(0).chargedSide());
    }

    @Test
    void 数量不等的对锁只配对最小边剩余敞口全额收取() {
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.TC2612, new MarketSnapshot(ReferenceData.TC2612, d,
                        BigDecimal.valueOf(5100), BigDecimal.valueOf(5000),
                        new PriceLimitState(2, Side.LONG)),
                ReferenceData.TC2703, market(ReferenceData.TC2703, 4800, 4780));
        MarginReport report = service.calculate(List.of(
                pos(ReferenceData.TC2612, Side.LONG, 10, 5000),
                pos(ReferenceData.TC2703, Side.SHORT, 4, 4850)), markets, d);

        // 多 10 手 / 空 4 手：配对 4 手（按较高的 TC2612 多头腿收），剩余 6 手多头全额
        LockedNetting n = report.nettings().get("TC");
        assertEquals(4, n.pairedLots());
        // 单手 TC2703 交易所保证金 = 4800×20×6% = 5,760；豁免 4 手 = 23,040
        assertEquals(0, new BigDecimal("23040.00").compareTo(n.exchangeSaving()));
        // 全额 135,240（TC2612: 5100×20×10×11%=112,200；TC2703: 4800×20×4×6%=23,040）
        assertEquals(0, new BigDecimal("135240.00").compareTo(report.grossExchangeMargin()));
        assertEquals(0, new BigDecimal("112200.00").compareTo(report.exchangeMarginOccupied()));
    }

    @Test
    void 超仓时保证金率随规模档抬高() {
        Map<Instrument, MarketSnapshot> markets = Map.of(
                ReferenceData.JC2701, market(ReferenceData.JC2701, 70800, 70000));
        MarginReport report = service.calculate(
                List.of(pos(ReferenceData.JC2701, Side.SHORT, 250, 71000)), markets, d);
        // 250 手落在 >200 档，交易所率 13%：70800×5×250×13% = 11,505,000
        assertEquals(0, new BigDecimal("11505000.00").compareTo(report.exchangeMarginOccupied()));
        // 公司率 15%
        assertEquals(0, new BigDecimal("13275000.00").compareTo(report.companyMarginOccupied()));
    }
}
