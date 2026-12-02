package com.futures.risk.m2m;

import com.futures.risk.domain.ClosedTrade;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.Side;
import com.futures.risk.util.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 逐日盯市服务。
 *
 * <p>持仓盈亏口径：</p>
 * <ul>
 *   <li>历史仓（开仓日早于交易日）：(今结算 − 昨结算) × 乘数 × 手数，空头取负；</li>
 *   <li>今日新开仓：(今结算 − 开仓均价) × 乘数 × 手数，空头取负。</li>
 * </ul>
 * <p>平仓盈亏来自当日 {@link ClosedTrade}，另计当日开/平仓手续费。</p>
 */
public final class MarkToMarketService {

    /**
     * 计算全部持仓的盯市盈亏明细与合计。
     */
    public MtmResult evaluate(List<Position> positions,
                              Map<Instrument, MarketSnapshot> markets,
                              LocalDate tradeDate) {
        List<PositionPnl> details = new ArrayList<>();
        BigDecimal totalFloating = BigDecimal.ZERO;

        for (Position p : positions) {
            MarketSnapshot m = markets.get(p.instrument());
            if (m == null) {
                throw new IllegalStateException("缺少行情数据: " + p.instrument().contractCode());
            }
            int historyLots = p.isHistoryOn(tradeDate) ? p.lots() : 0;
            int todayLots = p.lots() - historyLots;
            BigDecimal multiplier = p.instrument().product().multiplier();

            BigDecimal historyPnl = BigDecimal.ZERO;
            if (historyLots > 0) {
                BigDecimal diff = m.settlementPrice().subtract(m.prevSettlementPrice())
                        .multiply(multiplier)
                        .multiply(BigDecimal.valueOf(historyLots));
                historyPnl = p.side() == Side.LONG ? diff : diff.negate();
            }
            BigDecimal todayPnl = BigDecimal.ZERO;
            if (todayLots > 0) {
                BigDecimal diff = m.settlementPrice().subtract(p.openPrice())
                        .multiply(multiplier)
                        .multiply(BigDecimal.valueOf(todayLots));
                todayPnl = p.side() == Side.LONG ? diff : diff.negate();
            }
            BigDecimal floating = Money.money(historyPnl.add(todayPnl));
            totalFloating = totalFloating.add(floating);
            details.add(new PositionPnl(p.instrument().contractCode(), p.side(), p.lots(),
                    historyLots, todayLots, floating));
        }
        return new MtmResult(List.copyOf(details), Money.money(totalFloating));
    }

    /**
     * 当日平仓盈亏合计。
     */
    public BigDecimal realizedPnl(List<ClosedTrade> closedTrades) {
        return Money.money(closedTrades.stream()
                .map(ClosedTrade::realizedPnl)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /**
     * 当日费用合计（已平仓成交按平仓手续费计；当前持仓的开仓手续费按手数计）。
     */
    public BigDecimal feesOf(List<ClosedTrade> closedTrades, List<Position> openPositions) {
        BigDecimal fee = closedTrades.stream()
                .map(ClosedTrade::fee)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        for (Position p : openPositions) {
            fee = fee.add(p.instrument().product().feePerLot()
                    .multiply(BigDecimal.valueOf(p.lots())));
        }
        return Money.money(fee);
    }

    /**
     * @param details      分腿盯市明细
     * @param floatingPnl  持仓盯市盈亏合计
     */
    public record MtmResult(List<PositionPnl> details, BigDecimal floatingPnl) {
    }
}
