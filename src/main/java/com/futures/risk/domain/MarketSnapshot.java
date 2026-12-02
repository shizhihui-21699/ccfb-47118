package com.futures.risk.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 当日行情快照（逐日盯市输入）。
 *
 * @param instrument          合约
 * @param tradeDate           交易日
 * @param settlementPrice     当日结算价
 * @param prevSettlementPrice 上一交易日结算价
 * @param limitState          当日停板状态
 */
public record MarketSnapshot(
        Instrument instrument,
        LocalDate tradeDate,
        BigDecimal settlementPrice,
        BigDecimal prevSettlementPrice,
        PriceLimitState limitState
) {
    public MarketSnapshot {
        if (settlementPrice == null || settlementPrice.signum() <= 0) {
            throw new IllegalArgumentException("结算价必须为正数: " + instrument.contractCode());
        }
        if (prevSettlementPrice == null || prevSettlementPrice.signum() <= 0) {
            throw new IllegalArgumentException("昨结算价必须为正数: " + instrument.contractCode());
        }
        limitState = limitState == null ? PriceLimitState.NORMAL : limitState;
    }
}
