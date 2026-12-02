package com.futures.risk.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 具体合约（某品种的某月份合约）。
 *
 * @param product         所属品种
 * @param contractCode    合约代码，如 JC2701
 * @param lastTradeDate   最后交易日（进入交割月前的最后交易日，用于交割月分阶段提保的时间判断）
 * @param baseLimitRatio  正常情况下的涨跌停板幅度（绝对值，如 0.05 表示 ±5%）
 * @param limitRule       连续涨跌停扩板/提保规则；null 表示该合约不启用扩板规则
 */
public record Instrument(
        Product product,
        String contractCode,
        LocalDate lastTradeDate,
        BigDecimal baseLimitRatio,
        LimitRule limitRule
) {
    /** 距最后交易日的自然日天数（最后交易日当天为 0）。 */
    public long daysToLastTrade(LocalDate tradeDate) {
        return java.time.temporal.ChronoUnit.DAYS.between(tradeDate, lastTradeDate);
    }
}
