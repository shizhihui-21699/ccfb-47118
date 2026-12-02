package com.futures.risk.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 客户持仓腿（一个客户在一个合约上的单边持仓）。
 *
 * <p>历史仓与今日新开仓通过 {@code openDate} 区分：openDate 早于当前交易日即为历史仓，
 * 历史仓盯市按昨结算价起算，今仓按开仓均价起算。</p>
 *
 * @param clientId     客户号
 * @param instrument   合约
 * @param side         多/空
 * @param lots         手数
 * @param openPrice    开仓均价（今仓盯市基准；历史仓仅作参考）
 * @param openDate     开仓日期
 */
public record Position(
        String clientId,
        Instrument instrument,
        Side side,
        int lots,
        BigDecimal openPrice,
        LocalDate openDate
) {
    public Position {
        if (lots <= 0) {
            throw new IllegalArgumentException("持仓手数必须为正数: " + clientId + " " + instrument.contractCode());
        }
        if (openPrice == null || openPrice.signum() <= 0) {
            throw new IllegalArgumentException("开仓价必须为正数");
        }
    }

    public boolean isHistoryOn(LocalDate tradeDate) {
        return openDate.isBefore(tradeDate);
    }

    /** 单手合约价值 = 价格 × 合约乘数。 */
    public BigDecimal notionalPerLot(BigDecimal price) {
        return price.multiply(instrument.product().multiplier());
    }

    public Position withLots(int newLots) {
        return new Position(clientId, instrument, side, newLots, openPrice, openDate);
    }
}
