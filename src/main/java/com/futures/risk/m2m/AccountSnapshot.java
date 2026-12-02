package com.futures.risk.m2m;

import com.futures.risk.margin.MarginReport;

import java.math.BigDecimal;

/**
 * 客户账户逐日盯市快照（结算时点）。
 *
 * <ul>
 *   <li>客户权益 = 期初权益 + 当日平仓盈亏 + 持仓盯市盈亏 − 当日费用；</li>
 *   <li>可用资金 = 客户权益 − 公司保证金占用 − 冻结保证金；</li>
 *   <li>风险度 = 公司保证金占用 / 客户权益；</li>
 *   <li>维持保证金 = 交易所保证金占用 × 维持系数（不含公司加收，对锁净收后口径）；</li>
 *   <li>状态按风险度追保线与维持标准分级。</li>
 * </ul>
 */
public record AccountSnapshot(
        String clientId,
        String clientName,
        BigDecimal prevEquity,
        BigDecimal realizedPnl,
        BigDecimal floatingPnl,
        BigDecimal fees,
        BigDecimal equity,
        MarginReport marginReport,
        BigDecimal maintenanceMargin,
        BigDecimal availableFunds,
        BigDecimal riskRatio,
        RiskStatus status,
        String statusReason
) {
    /** 权益是否低于维持标准（强平触发条件）。 */
    public boolean belowMaintenance() {
        return equity.compareTo(maintenanceMargin) < 0;
    }
}
