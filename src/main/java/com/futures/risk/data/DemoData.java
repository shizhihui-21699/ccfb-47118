package com.futures.risk.data;

import com.futures.risk.domain.ClientAccount;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.PriceLimitState;
import com.futures.risk.domain.Side;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 演示场景数据：六个合约的当日行情 + 六个客户的持仓/资金。
 *
 * <p>场景覆盖：正常账户、风险度追保、超仓加收、交割月提保、连续停板扩板、
 * 同品种跨月对锁单边收取、强平恢复、资不抵债。</p>
 */
public final class DemoData {

    public static final LocalDate TRADE_DATE = ReferenceData.TRADE_DATE;
    private static final LocalDate HISTORY_OPEN = LocalDate.of(2026, 11, 20);
    private static final LocalDate TODAY_OPEN = TRADE_DATE;

    private DemoData() {
    }

    // ---------------------------------------------------------------------
    // 当日行情（结算价 / 昨结算 / 停板状态）
    // ---------------------------------------------------------------------

    public static Map<Instrument, MarketSnapshot> markets() {
        Map<Instrument, MarketSnapshot> map = new LinkedHashMap<>();
        put(map, ReferenceData.JC2701, 70800, 70000, PriceLimitState.NORMAL);
        put(map, ReferenceData.JC2702, 71200, 70500, PriceLimitState.NORMAL);
        put(map, ReferenceData.YD2701, 4200, 4150, PriceLimitState.NORMAL);
        put(map, ReferenceData.YD2705, 4080, 4060, PriceLimitState.NORMAL);
        // TC2612 已连续 2 日涨停：扩板至 ±10%，交易所保证金下限抬到 11%
        put(map, ReferenceData.TC2612, 5100, 5000, new PriceLimitState(2, Side.LONG));
        put(map, ReferenceData.TC2703, 4800, 4780, PriceLimitState.NORMAL);
        return Map.copyOf(map);
    }

    private static void put(Map<Instrument, MarketSnapshot> map, Instrument ins,
                            double settle, double prevSettle, PriceLimitState state) {
        map.put(ins, new MarketSnapshot(ins, TRADE_DATE,
                BigDecimal.valueOf(settle), BigDecimal.valueOf(prevSettle), state));
    }

    // ---------------------------------------------------------------------
    // 客户账户
    // ---------------------------------------------------------------------

    /** C001 正常账户：JC 多空跨月对锁，权益充裕。 */
    public static ClientAccount c001Normal() {
        return ClientAccount.builder("C001").name("稳健一号")
                .prevEquity(3_000_000)
                .addPosition(hist("C001", ReferenceData.JC2701, Side.LONG, 20, 69500))
                .addPosition(hist("C001", ReferenceData.JC2702, Side.SHORT, 20, 71800))
                .build();
    }

    /** C002 超仓加收：JC 单腿 250 手（>200 手档），且价格不利产生浮亏。 */
    public static ClientAccount c002Oversized() {
        return ClientAccount.builder("C002").name("铜牛私募")
                .prevEquity(9_000_000)
                .addPosition(hist("C002", ReferenceData.JC2701, Side.SHORT, 250, 69800))
                .build();
    }

    /** C003 跨月对锁大户：YD 300/300 手全锁，验证对锁单边收取与超仓档同时生效。 */
    public static ClientAccount c003Locked() {
        return ClientAccount.builder("C003").name("云豆套利")
                .prevEquity(2_500_000)
                .addPosition(hist("C003", ReferenceData.YD2701, Side.LONG, 300, 4100))
                .addPosition(hist("C003", ReferenceData.YD2705, Side.SHORT, 300, 4120))
                .build();
    }

    /** C004 触发强平：临近交割 TC2612 多单遭遇连续涨停提保，权益低于维持标准；TC2703 小对冲腿制造部分对锁。 */
    public static ClientAccount c004ForceLiquidation() {
        return ClientAccount.builder("C004").name("碳醇投机")
                .prevEquity(93_000)
                .addPosition(hist("C004", ReferenceData.TC2612, Side.LONG, 10, 4950))
                .addPosition(hist("C004", ReferenceData.TC2703, Side.SHORT, 4, 4850))
                .build();
    }

    /** C005 资不抵债：重仓临近交割合约且高位接盘，浮亏吞掉全部权益，全部平完仍穿仓。 */
    public static ClientAccount c005Insolvent() {
        return ClientAccount.builder("C005").name("高杠杆客户")
                .prevEquity(10_000)
                .addPosition(hist("C005", ReferenceData.TC2612, Side.LONG, 8, 5250))
                .build();
    }

    /** C006 追保边缘：风险度超过 100% 但权益仍高于维持标准（交易所口径）。 */
    public static ClientAccount c006MarginCall() {
        return ClientAccount.builder("C006").name("满仓客户")
                .prevEquity(2_000_000)
                .addPosition(today("C006", ReferenceData.JC2702, Side.LONG, 60, 71200))
                .build();
    }

    public static List<ClientAccount> allAccounts() {
        return List.of(c001Normal(), c002Oversized(), c003Locked(),
                c004ForceLiquidation(), c005Insolvent(), c006MarginCall());
    }

    private static Position hist(String clientId, Instrument ins, Side side, int lots, double openPrice) {
        return new Position(clientId, ins, side, lots, BigDecimal.valueOf(openPrice), HISTORY_OPEN);
    }

    private static Position today(String clientId, Instrument ins, Side side, int lots, double openPrice) {
        return new Position(clientId, ins, side, lots, BigDecimal.valueOf(openPrice), TODAY_OPEN);
    }
}
