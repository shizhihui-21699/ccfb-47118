package com.futures.risk.margin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 客户保证金计算报告（对锁净收后的实收口径）。
 *
 * @param legMargins             各持仓腿全额口径明细
 * @param nettings               各品种跨月对锁净收结果（无对锁品种不出现）
 * @param grossExchangeMargin    全额口径交易所保证金合计
 * @param grossCompanyMargin     全额口径公司保证金合计
 * @param exchangeMarginOccupied 净收后交易所保证金（实收，维持保证金判定基准）
 * @param companyMarginOccupied  净收后公司保证金（客户实际占用）
 * @param totalExchangeSaving    对锁豁免的交易所保证金合计
 * @param totalCompanySaving     对锁豁免的公司保证金合计
 */
public record MarginReport(
        List<LegMargin> legMargins,
        Map<String, LockedNetting> nettings,
        BigDecimal grossExchangeMargin,
        BigDecimal grossCompanyMargin,
        BigDecimal exchangeMarginOccupied,
        BigDecimal companyMarginOccupied,
        BigDecimal totalExchangeSaving,
        BigDecimal totalCompanySaving
) {
}
