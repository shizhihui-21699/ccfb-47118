package com.futures.risk.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 当日已平仓成交（用于计算平仓盈亏与手续费）。
 *
 * @param instrument   被平仓的合约
 * @param side         被平仓持仓的方向（LONG=平多，SHORT=平空）
 * @param lots         平仓手数
 * @param openPrice    该部分持仓的开仓均价
 * @param closePrice   平仓成交价
 * @param tradeDate    成交日期
 */
public record ClosedTrade(
        Instrument instrument,
        Side side,
        int lots,
        BigDecimal openPrice,
        BigDecimal closePrice,
        LocalDate tradeDate
) {
    public ClosedTrade {
        if (lots <= 0) {
            throw new IllegalArgumentException("平仓手数必须为正数");
        }
    }

    /**
     * 平仓盈亏（不含手续费）。
     * 平多：(平仓价 − 开仓价) × 乘数 × 手数；平空方向相反。
     */
    public BigDecimal realizedPnl() {
        BigDecimal diff = closePrice.subtract(openPrice)
                .multiply(instrument.product().multiplier())
                .multiply(BigDecimal.valueOf(lots));
        return side == Side.LONG ? diff : diff.negate();
    }

    public BigDecimal fee() {
        return instrument.product().feePerLot().multiply(BigDecimal.valueOf(lots));
    }
}
