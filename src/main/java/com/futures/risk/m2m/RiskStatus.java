package com.futures.risk.m2m;

import java.math.BigDecimal;

/**
 * 账户风险状态分级。
 */
public enum RiskStatus {
    /** 风险度低于追保线，正常。 */
    NORMAL,
    /** 达到追保线但未触及强平线，通知追保。 */
    MARGIN_CALL,
    /** 权益低于维持保证金标准，触发强平。 */
    FORCE_LIQUIDATION,
    /** 全部持仓平掉后权益仍为负，资不抵债。 */
    INSOLVENT
}
