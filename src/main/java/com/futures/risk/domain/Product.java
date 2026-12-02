package com.futures.risk.domain;

import java.math.BigDecimal;

/**
 * 虚构期货品种定义。
 *
 * @param code            品种代码
 * @param name            品种名称
 * @param multiplier      合约乘数（每手吨数/数量单位）
 * @param tickSize        最小变动价位
 * @param baseExchangeRate 交易所基准保证金率（未触发任何加收规则时的下限）
 * @param companySurcharge 期货公司在交易所保证金之上的加收点数（公司率 = 交易所率 + 加收）
 * @param feePerLot       开/平仓手续费（元/手，单边）
 */
public record Product(
        String code,
        String name,
        BigDecimal multiplier,
        BigDecimal tickSize,
        BigDecimal baseExchangeRate,
        BigDecimal companySurcharge,
        BigDecimal feePerLot
) {
    public Product {
        if (multiplier == null || multiplier.signum() <= 0) {
            throw new IllegalArgumentException("合约乘数必须为正数: " + code);
        }
        if (baseExchangeRate == null || baseExchangeRate.signum() <= 0) {
            throw new IllegalArgumentException("基准保证金率必须为正数: " + code);
        }
        companySurcharge = companySurcharge == null ? BigDecimal.ZERO : companySurcharge;
        feePerLot = feePerLot == null ? BigDecimal.ZERO : feePerLot;
    }

    /** 公司端保证金率 = 交易所率 + 公司加收。 */
    public BigDecimal companyRate(BigDecimal exchangeRate) {
        return exchangeRate.add(companySurcharge);
    }
}
