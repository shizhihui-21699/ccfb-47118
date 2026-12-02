package com.futures.risk.m2m;

import java.math.BigDecimal;

/**
 * 单条持仓腿的盯市盈亏明细。
 *
 * @param contractCode 合约代码
 * @param side         方向
 * @param lots         手数
 * @param historyLots  历史仓手数（按昨结算价起算）
 * @param todayLots    今日新开仓手数（按开仓价起算）
 * @param floatingPnl  持仓盯市盈亏（合计）
 */
public record PositionPnl(
        String contractCode,
        com.futures.risk.domain.Side side,
        int lots,
        int historyLots,
        int todayLots,
        BigDecimal floatingPnl
) {
}
