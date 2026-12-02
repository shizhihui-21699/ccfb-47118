package com.futures.risk.rules;

import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.Product;
import com.futures.risk.domain.Side;
import com.futures.risk.util.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 保证金率规则引擎。
 *
 * <p>合成逻辑：交易所保证金率 = max(品种基准率, 各规则命中下限)；
 * 公司保证金率 = 交易所率 + 品种公司加收点数。所有命中原因随结果返回，可追溯。</p>
 */
public final class MarginRuleEngine {

    private final List<MarginAdjustmentRule> rules;
    private final LimitBoardRule limitBoardRule;

    public MarginRuleEngine(List<MarginAdjustmentRule> rules) {
        this.rules = List.copyOf(rules);
        this.limitBoardRule = rules.stream()
                .filter(r -> r instanceof LimitBoardRule)
                .map(r -> (LimitBoardRule) r)
                .findFirst()
                .orElseGet(() -> new LimitBoardRule());
    }

    /**
     * 评估客户全部持仓腿的有效保证金率。
     *
     * @param positions 客户持仓
     * @param markets   合约 → 当日行情
     * @param tradeDate 交易日
     * @return 与持仓腿一一对应的评估结果
     */
    public List<RateEvaluation> evaluateAll(List<Position> positions,
                                            Map<Instrument, MarketSnapshot> markets,
                                            LocalDate tradeDate) {
        Map<Product, Integer> productTotals = buildProductTotals(positions);
        List<RateEvaluation> results = new ArrayList<>(positions.size());
        for (Position p : positions) {
            MarketSnapshot market = markets.get(p.instrument());
            if (market == null) {
                throw new IllegalStateException("缺少行情数据: " + p.instrument().contractCode());
            }
            MarginRuleContext ctx = new MarginRuleContext(
                    p.instrument(), market, tradeDate, p.side(), p.lots(),
                    productTotals.getOrDefault(p.instrument().product(), 0));
            results.add(evaluate(ctx));
        }
        return results;
    }

    public RateEvaluation evaluate(MarginRuleContext ctx) {
        Product product = ctx.instrument().product();
        BigDecimal floor = product.baseExchangeRate();
        List<String> reasons = new ArrayList<>();
        for (MarginAdjustmentRule rule : rules) {
            MarginAdjustmentRule.RuleHit hit = rule.evaluate(ctx);
            if (hit.hit()) {
                reasons.add(hit.reason());
                if (hit.floor().compareTo(floor) > 0) {
                    floor = hit.floor();
                }
            }
        }
        BigDecimal exchangeRate = Money.rate(floor);
        BigDecimal companyRate = Money.rate(product.companyRate(exchangeRate));
        BigDecimal nextLimitRatio = Money.rate(limitBoardRule.nextLimitRatio(ctx));
        return new RateEvaluation(ctx, exchangeRate, companyRate, nextLimitRatio, List.copyOf(reasons));
    }

    private Map<Product, Integer> buildProductTotals(List<Position> positions) {
        Map<Product, Integer> totals = new java.util.HashMap<>();
        for (Position p : positions) {
            totals.merge(p.instrument().product(), p.lots(), Integer::sum);
        }
        return totals;
    }

    /**
     * 单腿保证金率评估结果。
     *
     * @param context        评估上下文
     * @param exchangeRate   合成后的交易所保证金率
     * @param companyRate    公司端保证金率（含公司加收）
     * @param nextLimitRatio 下一交易日涨跌停幅度（扩板规则可能抬高）
     * @param hitReasons     全部命中规则的可追溯原因（未命中任何规则时为空）
     */
    public record RateEvaluation(
            MarginRuleContext context,
            BigDecimal exchangeRate,
            BigDecimal companyRate,
            BigDecimal nextLimitRatio,
            List<String> hitReasons
    ) {
        public Instrument instrument() {
            return context.instrument();
        }

        public Side side() {
            return context.side();
        }

        public int lots() {
            return context.lots();
        }
    }
}
