package com.futures.risk.liquidation;

import java.math.BigDecimal;

/**
 * 一笔强平动作（逐手；同合约同方向连续平仓会产生多条步骤，便于审计每一步的风险变化）。
 *
 * @param sequence          序号（从 1 开始）
 * @param contractCode      被平合约
 * @param side              被平持仓方向
 * @param lots              本步平仓手数
 * @param fillPrice         预估成交价
 * @param realizedPnl       本步平仓盈亏（相对当日结算价口径，与盯市估值衔接避免重复计盈亏）
 * @param fee               本步平仓手续费
 * @param equityAfter       平仓后客户权益
 * @param exchangeMarginAfter 平仓后交易所保证金占用（对锁净收后）
 * @param companyMarginAfter  平仓后公司保证金占用
 * @param maintenanceAfter  平仓后维持标准
 * @param targetEquity      本步对应的恢复目标
 * @param recovered         平仓后是否已恢复到维持标准之上
 * @param reason            选择该腿平仓的排序原因
 */
public record LiquidationStep(
        int sequence,
        String contractCode,
        com.futures.risk.domain.Side side,
        int lots,
        BigDecimal fillPrice,
        BigDecimal realizedPnl,
        BigDecimal fee,
        BigDecimal equityAfter,
        BigDecimal exchangeMarginAfter,
        BigDecimal companyMarginAfter,
        BigDecimal maintenanceAfter,
        BigDecimal targetEquity,
        boolean recovered,
        String reason
) {
}
