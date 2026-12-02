package com.futures.risk.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * 连续涨跌停扩板并提高保证金规则（虚构交易所规则）。
 *
 * <p>每出现一个同方向连续涨跌停板，涨跌幅在 {@code limitRatio} 给出新的幅度，
 * 同时保证金率不得低于 {@code marginFloor}；第 {@code consecutiveDays} 天（1 起算）触发。
 * 序列按连续天数升序排列，例如：
 * 第1板 5%/8%，第2板 8%/10%，第3板 10%/12%（收市后结算时对持仓生效）。</p>
 *
 * @param directionBias 适用的停板方向；null 表示多空双向停板均适用
 * @param tiers         连续停板档位，按 consecutiveDays 升序
 */
public record LimitRule(Side directionBias, List<Tier> tiers) {

    /**
     * @param consecutiveDays 连续停板天数（1 = 当日是第一个停板）
     * @param limitRatio      该板次生效的涨跌停幅度（绝对值）
     * @param marginFloor     该板次的保证金率下限
     */
    public record Tier(int consecutiveDays, BigDecimal limitRatio, BigDecimal marginFloor) {
    }

    public LimitRule {
        tiers = List.copyOf(tiers);
        if (tiers.isEmpty()) {
            throw new IllegalArgumentException("扩板规则至少需要一个档位");
        }
        for (int i = 1; i < tiers.size(); i++) {
            if (tiers.get(i).consecutiveDays() <= tiers.get(i - 1).consecutiveDays()) {
                throw new IllegalArgumentException("扩板档位必须按连续天数升序");
            }
        }
    }

    /**
     * 取当前连续停板天数对应的档位；未达到任何档位返回 null（按正常板处理）。
     *
     * @param days      当前已连续停板天数（含当日）
     * @param direction 当日停板方向（多头持仓遇涨停/空头持仓遇跌停为不利方向，规则本身双向适用）
     */
    public Tier tierFor(int days, Side direction) {
        if (days <= 0) {
            return null;
        }
        if (directionBias != null && direction != directionBias) {
            return null;
        }
        Tier matched = null;
        for (Tier tier : tiers) {
            if (tier.consecutiveDays() <= days) {
                matched = tier;
            } else {
                break;
            }
        }
        return matched;
    }
}
