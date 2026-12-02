package com.futures.risk.rules;

import java.math.BigDecimal;

/**
 * 保证金调整规则。每条规则只负责给出一个保证金率<strong>下限</strong>与命中说明，
 * 规则之间不互相覆盖，最终交易所保证金率由规则引擎取基准率与所有下限的最大值。
 */
public interface MarginAdjustmentRule {

    /** 规则名称，用于命中原因展示。 */
    String name();

    /**
     * 评估规则。
     *
     * @return 命中时返回下限与原因；未命中返回 {@link RuleHit#miss()}
     */
    RuleHit evaluate(MarginRuleContext ctx);

    /**
     * @param hit     是否命中
     * @param floor   命中时的保证金率下限
     * @param reason  可追溯的命中原因（合约/档位/实际规模等）
     */
    record RuleHit(boolean hit, BigDecimal floor, String reason) {

        public static RuleHit miss() {
            return new RuleHit(false, null, "");
        }

        public static RuleHit of(BigDecimal floor, String reason) {
            return new RuleHit(true, floor, reason);
        }
    }
}
