package com.futures.risk.rules;

import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;

import java.time.LocalDate;

/**
 * 保证金率规则评估上下文：一次评估对应「某客户在某合约上的一条持仓腿」。
 *
 * @param instrument       合约
 * @param market           当日行情
 * @param tradeDate        交易日
 * @param side             持仓方向
 * @param lots             该腿手数（超仓规则按单腿口径判定）
 * @param productTotalLots 该客户在同品种全部合约上的总手数（多空绝对值之和）
 */
public record MarginRuleContext(
        Instrument instrument,
        MarketSnapshot market,
        LocalDate tradeDate,
        com.futures.risk.domain.Side side,
        int lots,
        int productTotalLots
) {
}
