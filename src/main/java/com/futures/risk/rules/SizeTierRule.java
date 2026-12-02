package com.futures.risk.rules;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 超仓加收规则：客户在同品种上的总持仓超过分档门槛时，对该品种全部持仓腿加收保证金。
 *
 * <p>判定口径取客户在该品种全部合约上的总手数（多空绝对值之和，与对锁净收前的规模口径一致），
 * 取所有已满足档位中下限最高的一档。例如 YD 品种：&gt;200 手 10%、&gt;400 手 13%。
 * 规则实例绑定单一品种。</p>
 */
public final class SizeTierRule implements MarginAdjustmentRule {

    /**
     * @param minLots     品种总手数 &gt; 该门槛时触发
     * @param marginFloor 该档保证金率下限
     */
    public record Tier(int minLots, BigDecimal marginFloor) {
    }

    private final String productCode;
    private final String ruleName;
    private final List<Tier> tiers;

    public SizeTierRule(String productCode, String ruleName, List<Tier> tiers) {
        this.productCode = Objects.requireNonNull(productCode, "品种代码不能为空");
        this.ruleName = ruleName;
        this.tiers = tiers.stream()
                .sorted(Comparator.comparingInt(Tier::minLots))
                .toList();
        if (this.tiers.isEmpty()) {
            throw new IllegalArgumentException("超仓加收规则至少需要一个档位");
        }
    }

    @Override
    public String name() {
        return ruleName;
    }

    @Override
    public RuleHit evaluate(MarginRuleContext ctx) {
        if (!ctx.instrument().product().code().equals(productCode)) {
            return RuleHit.miss();
        }
        int totalLots = ctx.productTotalLots();
        Tier matched = null;
        for (Tier tier : tiers) {
            if (totalLots > tier.minLots()) {
                matched = tier;
            } else {
                break;
            }
        }
        if (matched == null) {
            return RuleHit.miss();
        }
        return RuleHit.of(matched.marginFloor(),
                String.format("%s: %s 品种总持仓%d手(>%d), 保证金下限 %.2f%%",
                        ruleName, productCode, totalLots,
                        matched.minLots(), matched.marginFloor().movePointRight(2)));
    }
}
