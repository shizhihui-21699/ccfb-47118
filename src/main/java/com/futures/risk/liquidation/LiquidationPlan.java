package com.futures.risk.liquidation;

import com.futures.risk.m2m.RiskStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * 强平测算结果。
 *
 * @param clientId          客户号
 * @param initialEquity     测算前权益
 * @param initialMaintenance 测算前维持标准
 * @param initialGap        初始资金缺口（维持标准 − 权益，为正表示不足）
 * @param fillPolicyName    成交价口径
 * @param steps             逐手平仓步骤
 * @param totalLotsClosed   累计平仓手数
 * @param finalEquity       测算后权益
 * @param finalMaintenance  测算后维持标准
 * @param status            NORMAL=已恢复；FORCE_LIQUIDATION=全部平完仍不达标；INSOLVENT=权益为负
 * @param summary           结论文字
 */
public record LiquidationPlan(
        String clientId,
        BigDecimal initialEquity,
        BigDecimal initialMaintenance,
        BigDecimal initialGap,
        String fillPolicyName,
        List<LiquidationStep> steps,
        int totalLotsClosed,
        BigDecimal finalEquity,
        BigDecimal finalMaintenance,
        RiskStatus status,
        String summary
) {
    public boolean recovered() {
        return status == RiskStatus.NORMAL;
    }
}
