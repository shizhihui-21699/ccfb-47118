package com.futures.risk.rules;

import com.futures.risk.domain.Instrument;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 交割月分阶段提保规则：距最后交易日越近，保证金率下限越高。
 *
 * <p>档位以「距最后交易日不超过 N 个自然日」为触发条件，取所有已满足档位中最严格（下限最大）的一档。
 * 例如 JC 品种：≤30 天 10%、≤15 天 15%、≤5 天 20%。规则实例绑定单一品种。</p>
 */
public final class DeliveryTierRule implements MarginAdjustmentRule {

    /**
     * @param maxDaysBeforeLastTrade 距最后交易日天数 ≤ 该值时触发
     * @param marginFloor            该档保证金率下限
     */
    public record Tier(int maxDaysBeforeLastTrade, BigDecimal marginFloor) {
    }

    private final String productCode;
    private final String ruleName;
    private final List<Tier> tiers;

    public DeliveryTierRule(String productCode, String ruleName, List<Tier> tiers) {
        this.productCode = Objects.requireNonNull(productCode, "品种代码不能为空");
        this.ruleName = ruleName;
        this.tiers = tiers.stream()
                .sorted(Comparator.comparingInt(Tier::maxDaysBeforeLastTrade))
                .toList();
        if (this.tiers.isEmpty()) {
            throw new IllegalArgumentException("交割月提保规则至少需要一个档位");
        }
    }

    @Override
    public String name() {
        return ruleName;
    }

    @Override
    public RuleHit evaluate(MarginRuleContext ctx) {
        Instrument ins = ctx.instrument();
        if (!ins.product().code().equals(productCode)) {
            return RuleHit.miss();
        }
        long days = ins.daysToLastTrade(ctx.tradeDate());
        if (days < 0) {
            // 已过最后交易日的合约不应再有持仓，按最严档处理并在原因中标注异常
            Tier strictest = tiers.get(tiers.size() - 1);
            return RuleHit.of(strictest.marginFloor(),
                    String.format("%s: %s 已过最后交易日(%d天), 按最严档 %.2f%%",
                            ruleName, ins.contractCode(), days,
                            strictest.marginFloor().movePointRight(2)));
        }
        Tier matched = null;
        for (Tier tier : tiers) {
            // 档位按触发天数升序（如 30→15→5），天数越小下限越高；
            // 全部满足的档位都要比较，取下限最高者，不能提前 break
            if (days <= tier.maxDaysBeforeLastTrade()
                    && (matched == null || tier.marginFloor().compareTo(matched.marginFloor()) > 0)) {
                matched = tier;
            }
        }
        if (matched == null) {
            return RuleHit.miss();
        }
        return RuleHit.of(matched.marginFloor(),
                String.format("%s: %s 距最后交易日%d天(≤%d), 保证金下限 %.2f%%",
                        ruleName, ins.contractCode(), days,
                        matched.maxDaysBeforeLastTrade(),
                        matched.marginFloor().movePointRight(2)));
    }
}
