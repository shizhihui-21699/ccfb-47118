package com.futures.risk.liquidation;

import java.math.BigDecimal;

/**
 * 强平测算参数。
 *
 * @param fillPolicy          预估成交价策略
 * @param targetFactor        恢复目标系数：目标权益 = 平仓后交易所保证金 × 该系数（默认 1.0，即回到维持标准）
 * @param preferLossMaking    是否优先平掉浮亏最大的腿（默认 true）
 * @param preferHighMargin    浮亏相当时是否优先平单手保证金高的腿（默认 true，释放保证金效率高）
 * @param preferNearDelivery  再相当时是否优先平临近交割月的合约（默认 true，被动提保压力大）
 */
public record LiquidationConfig(
        FillPricePolicy fillPolicy,
        BigDecimal targetFactor,
        boolean preferLossMaking,
        boolean preferHighMargin,
        boolean preferNearDelivery
) {

    public static LiquidationConfig defaultConfig() {
        return new LiquidationConfig(FillPricePolicy.settlementPrice(),
                BigDecimal.ONE, true, true, true);
    }

    public static LiquidationConfig conservative() {
        return new LiquidationConfig(FillPricePolicy.worstLimitPrice(),
                BigDecimal.ONE, true, true, true);
    }
}
