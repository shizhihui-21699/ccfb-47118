package com.futures.risk.data;

import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.LimitRule;
import com.futures.risk.domain.Product;
import com.futures.risk.rules.DeliveryTierRule;
import com.futures.risk.domain.LimitRule.Tier;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 虚构品种与合约参考数据（演示与测试共用）。
 *
 * <p>三个虚构品种，规则参数各不相同，覆盖全部业务难点：</p>
 * <ul>
 *   <li>JC 晶铜：5 吨/手，基准 8%，交割月三档提保（≤30/≤15/≤5 天），超仓三档，扩板规则完整；</li>
 *   <li>YD 云豆：10 吨/手，基准 7%，交割月两档提保，超仓两档，扩板规则完整；</li>
 *   <li>TC 碳醇：20 吨/手，基准 6%，仅临近交割一档提保，不设超仓加收，扩板规则完整。</li>
 * </ul>
 */
public final class ReferenceData {

    public static final LocalDate TRADE_DATE = LocalDate.of(2026, 12, 3);

    private ReferenceData() {
    }

    // ---------------------------------------------------------------------
    // 品种定义
    // ---------------------------------------------------------------------

    /** 晶铜：工业金属虚构品种。 */
    public static final Product JC = new Product(
            "JC", "晶铜", bd(5), bd(10),
            rate("0.08"), rate("0.02"), bd(30));

    /** 云豆：农产品虚构品种。 */
    public static final Product YD = new Product(
            "YD", "云豆", bd(10), bd(1),
            rate("0.07"), rate("0.02"), bd(6));

    /** 碳醇：化工虚构品种。 */
    public static final Product TC = new Product(
            "TC", "碳醇", bd(20), bd(1),
            rate("0.06"), rate("0.03"), bd(10));

    public static final List<Product> PRODUCTS = List.of(JC, YD, TC);

    // ---------------------------------------------------------------------
    // 合约定义（每品种两个月份合约，制造跨月对锁场景）
    // ---------------------------------------------------------------------

    public static final Instrument JC2701 = new Instrument(
            JC, "JC2701", LocalDate.of(2027, 1, 15), rate("0.05"), jcLimitRule());
    public static final Instrument JC2702 = new Instrument(
            JC, "JC2702", LocalDate.of(2027, 2, 15), rate("0.05"), jcLimitRule());

    public static final Instrument YD2701 = new Instrument(
            YD, "YD2701", LocalDate.of(2027, 1, 10), rate("0.04"), ydLimitRule());
    public static final Instrument YD2705 = new Instrument(
            YD, "YD2705", LocalDate.of(2027, 5, 10), rate("0.04"), ydLimitRule());

    public static final Instrument TC2612 = new Instrument(
            TC, "TC2612", LocalDate.of(2026, 12, 25), rate("0.06"), tcLimitRule());
    public static final Instrument TC2703 = new Instrument(
            TC, "TC2703", LocalDate.of(2027, 3, 25), rate("0.06"), tcLimitRule());

    public static final List<Instrument> INSTRUMENTS =
            List.of(JC2701, JC2702, YD2701, YD2705, TC2612, TC2703);

    private static Map<String, Instrument> instrumentIndex;

    public static Instrument instrument(String code) {
        if (instrumentIndex == null) {
            instrumentIndex = new LinkedHashMap<>();
            for (Instrument i : INSTRUMENTS) {
                instrumentIndex.put(i.contractCode(), i);
            }
        }
        Instrument ins = instrumentIndex.get(code);
        if (ins == null) {
            throw new IllegalArgumentException("未知合约: " + code);
        }
        return ins;
    }

    // ---------------------------------------------------------------------
    // 连续涨跌停扩板/提保规则（三品种同结构、不同参数）
    // ---------------------------------------------------------------------

    private static LimitRule jcLimitRule() {
        return new LimitRule(null, List.of(
                new Tier(1, rate("0.07"), rate("0.10")),
                new Tier(2, rate("0.09"), rate("0.12")),
                new Tier(3, rate("0.11"), rate("0.14"))));
    }

    private static LimitRule ydLimitRule() {
        return new LimitRule(null, List.of(
                new Tier(1, rate("0.06"), rate("0.09")),
                new Tier(2, rate("0.08"), rate("0.11")),
                new Tier(3, rate("0.10"), rate("0.13"))));
    }

    private static LimitRule tcLimitRule() {
        return new LimitRule(null, List.of(
                new Tier(1, rate("0.08"), rate("0.08")),
                new Tier(2, rate("0.10"), rate("0.11")),
                new Tier(3, rate("0.12"), rate("0.13"))));
    }

    // ---------------------------------------------------------------------
    // 交割月分阶段提保规则
    // ---------------------------------------------------------------------

    /** JC：≤30 天 10%、≤15 天 15%、≤5 天 20%。 */
    public static DeliveryTierRule jcDeliveryRule() {
        return new DeliveryTierRule(JC.code(), "JC交割月分阶段提保", List.of(
                new DeliveryTierRule.Tier(30, rate("0.10")),
                new DeliveryTierRule.Tier(15, rate("0.15")),
                new DeliveryTierRule.Tier(5, rate("0.20"))));
    }

    /** YD：≤20 天 9%、≤10 天 13%。 */
    public static DeliveryTierRule ydDeliveryRule() {
        return new DeliveryTierRule(YD.code(), "YD交割月分阶段提保", List.of(
                new DeliveryTierRule.Tier(20, rate("0.09")),
                new DeliveryTierRule.Tier(10, rate("0.13"))));
    }

    /** TC：≤15 天 12%（只设临近交割一档）。 */
    public static DeliveryTierRule tcDeliveryRule() {
        return new DeliveryTierRule(TC.code(), "TC交割月提保", List.of(
                new DeliveryTierRule.Tier(15, rate("0.12"))));
    }

    // ---------------------------------------------------------------------
    // 超仓加收规则（TC 不设超仓加收）
    // ---------------------------------------------------------------------

    /** JC：品种总持仓 &gt;100 手 10%、&gt;200 手 13%、&gt;400 手 16%。 */
    public static com.futures.risk.rules.SizeTierRule jcSizeRule() {
        return new com.futures.risk.rules.SizeTierRule(JC.code(), "JC超仓加收", List.of(
                new com.futures.risk.rules.SizeTierRule.Tier(100, rate("0.10")),
                new com.futures.risk.rules.SizeTierRule.Tier(200, rate("0.13")),
                new com.futures.risk.rules.SizeTierRule.Tier(400, rate("0.16"))));
    }

    /** YD：品种总持仓 &gt;200 手 10%、&gt;400 手 13%。 */
    public static com.futures.risk.rules.SizeTierRule ydSizeRule() {
        return new com.futures.risk.rules.SizeTierRule(YD.code(), "YD超仓加收", List.of(
                new com.futures.risk.rules.SizeTierRule.Tier(200, rate("0.10")),
                new com.futures.risk.rules.SizeTierRule.Tier(400, rate("0.13"))));
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }

    private static BigDecimal rate(String v) {
        return new BigDecimal(v);
    }
}
