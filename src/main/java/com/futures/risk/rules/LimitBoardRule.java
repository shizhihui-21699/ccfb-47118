package com.futures.risk.rules;

import com.futures.risk.domain.LimitRule;
import com.futures.risk.domain.PriceLimitState;

import java.math.BigDecimal;

/**
 * 连续涨跌停扩板提保规则：合约当日处于同方向连续停板时，按板次抬高保证金率下限。
 *
 * <p>规则数据挂在 {@link LimitRule}（合约级），本类负责把停板状态翻译成保证金率命中。
 * 扩板后的下一交易日涨跌幅由 {@link #nextLimitRatio} 另行输出，供风控展示与明日风控准备。</p>
 */
public final class LimitBoardRule implements MarginAdjustmentRule {

    private static final String RULE_NAME = "连续涨跌停扩板提保";

    @Override
    public String name() {
        return RULE_NAME;
    }

    @Override
    public RuleHit evaluate(MarginRuleContext ctx) {
        LimitRule rule = ctx.instrument().limitRule();
        PriceLimitState state = ctx.market().limitState();
        if (rule == null || !state.isAtLimit()) {
            return RuleHit.miss();
        }
        LimitRule.Tier tier = rule.tierFor(state.consecutiveLimitDays(), state.limitDirection());
        if (tier == null) {
            return RuleHit.miss();
        }
        String dirText = state.limitDirection() == com.futures.risk.domain.Side.LONG ? "涨停" : "跌停";
        return RuleHit.of(tier.marginFloor(),
                String.format("%s: %s 连续%d日%s, 扩板至±%.2f%%, 保证金下限 %.2f%%",
                        RULE_NAME, ctx.instrument().contractCode(),
                        state.consecutiveLimitDays(), dirText,
                        tier.limitRatio().movePointRight(2),
                        tier.marginFloor().movePointRight(2)));
    }

    /**
     * 计算下一交易日适用的涨跌停幅度：处于连续停板时取扩板后幅度，否则取合约基准幅度。
     */
    public BigDecimal nextLimitRatio(MarginRuleContext ctx) {
        LimitRule rule = ctx.instrument().limitRule();
        PriceLimitState state = ctx.market().limitState();
        BigDecimal base = ctx.instrument().baseLimitRatio();
        if (rule == null || !state.isAtLimit()) {
            return base;
        }
        LimitRule.Tier tier = rule.tierFor(state.consecutiveLimitDays(), state.limitDirection());
        return tier == null ? base : tier.limitRatio();
    }
}
