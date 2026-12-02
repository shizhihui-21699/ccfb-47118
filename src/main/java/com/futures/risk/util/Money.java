package com.futures.risk.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 金额与比率的统一舍入工具。
 *
 * <p>金额一律保留 2 位小数（人民币分），比率保留 6 位小数，统一 HALF_UP，
 * 避免各服务各自舍入导致的口径不一致。</p>
 */
public final class Money {

    /** 金额精度（元，2 位小数到分）。 */
    public static final int MONEY_SCALE = 2;
    /** 比率精度（如 0.120000 表示 12%）。 */
    public static final int RATE_SCALE = 6;
    /** 风险度等无量纲输出精度。 */
    public static final int RATIO_SCALE = 6;

    private Money() {
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal money(double value) {
        return money(BigDecimal.valueOf(value));
    }

    public static BigDecimal rate(BigDecimal value) {
        return value.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal rate(double value) {
        return rate(BigDecimal.valueOf(value));
    }

    public static BigDecimal ratio(BigDecimal value) {
        return value.setScale(RATIO_SCALE, RoundingMode.HALF_UP);
    }

    /** 安全除法，分母为 0 时返回 0（用于无持仓时的风险度等场景）。 */
    public static BigDecimal divideOrZero(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.signum() == 0) {
            return BigDecimal.ZERO.setScale(RATIO_SCALE, RoundingMode.HALF_UP);
        }
        return numerator.divide(denominator, RATIO_SCALE, RoundingMode.HALF_UP);
    }
}
