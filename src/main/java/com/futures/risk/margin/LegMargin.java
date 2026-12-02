package com.futures.risk.margin;

import java.math.BigDecimal;

/**
 * 单条持仓腿的保证金明细（净收计算前的全额口径与净收后的实收口径）。
 *
 * @param contractCode      合约代码
 * @param productCode       品种代码
 * @param side              持仓方向
 * @param lots              手数
 * @param settlementPrice   当日结算价
 * @param exchangeRate      交易所保证金率
 * @param companyRate       公司端保证金率
 * @param grossExchangeMargin 全额口径交易所保证金（未做对锁净收）
 * @param grossCompanyMargin  全额口径公司保证金
 */
public record LegMargin(
        String contractCode,
        String productCode,
        com.futures.risk.domain.Side side,
        int lots,
        BigDecimal settlementPrice,
        BigDecimal exchangeRate,
        BigDecimal companyRate,
        BigDecimal grossExchangeMargin,
        BigDecimal grossCompanyMargin
) {
    /** 单手交易所保证金。 */
    public BigDecimal exchangePerLot() {
        return grossExchangeMargin.divide(BigDecimal.valueOf(lots),
                com.futures.risk.util.Money.RATE_SCALE, java.math.RoundingMode.HALF_UP);
    }

    /** 单手公司保证金。 */
    public BigDecimal companyPerLot() {
        return grossCompanyMargin.divide(BigDecimal.valueOf(lots),
                com.futures.risk.util.Money.RATE_SCALE, java.math.RoundingMode.HALF_UP);
    }
}
