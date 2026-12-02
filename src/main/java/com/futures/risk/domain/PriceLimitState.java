package com.futures.risk.domain;

/**
 * 某合约当日的停板状态（结算数据的一部分）。
 *
 * @param consecutiveLimitDays 同方向连续停板天数（含当日）；0 表示当日未封板
 * @param limitDirection       最近一次停板方向：LONG=涨停，SHORT=跌停；未封板时为 null
 */
public record PriceLimitState(int consecutiveLimitDays, Side limitDirection) {

    public static final PriceLimitState NORMAL = new PriceLimitState(0, null);

    public PriceLimitState {
        if (consecutiveLimitDays < 0) {
            throw new IllegalArgumentException("连续停板天数不能为负");
        }
        if (consecutiveLimitDays > 0 && limitDirection == null) {
            throw new IllegalArgumentException("存在连续停板时必须给出停板方向");
        }
    }

    public boolean isAtLimit() {
        return consecutiveLimitDays > 0;
    }
}
