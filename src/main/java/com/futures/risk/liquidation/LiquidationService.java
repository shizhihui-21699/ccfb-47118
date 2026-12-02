package com.futures.risk.liquidation;

import com.futures.risk.domain.ClientAccount;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.Side;
import com.futures.risk.m2m.AccountSnapshot;
import com.futures.risk.m2m.RiskStatus;
import com.futures.risk.margin.LegMargin;
import com.futures.risk.margin.MarginReport;
import com.futures.risk.margin.MarginService;
import com.futures.risk.util.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 强平测算服务。
 *
 * <p>当客户权益低于维持标准（交易所保证金占用 × 维持系数）时，逐手模拟平仓，
 * 每平一手都基于剩余持仓<strong>重新计算全部保证金</strong>——超仓加收档会随规模下降退出、
 * 跨月对锁会重新配对，保证测算结果与真实结算口径一致。</p>
 *
 * <p>平仓腿选择为可配置的贪心优先级：浮亏最大 → 单手保证金最高 → 最临近交割月 → 合约代码。
 * 平仓盈亏按（预估成交价 − 当日结算价）计算增量，与盯市估值衔接，不重复计盈亏。</p>
 */
public final class LiquidationService {

    private final MarginService marginService;
    private final LiquidationConfig config;
    private final BigDecimal maintenanceFactor;

    public LiquidationService(MarginService marginService,
                              LiquidationConfig config,
                              BigDecimal maintenanceFactor) {
        this.marginService = marginService;
        this.config = config;
        this.maintenanceFactor = maintenanceFactor;
    }

    public static LiquidationService withDefaults(MarginService marginService) {
        return new LiquidationService(marginService,
                LiquidationConfig.defaultConfig(), BigDecimal.ONE);
    }

    public LiquidationPlan plan(ClientAccount account,
                                AccountSnapshot snapshot,
                                Map<Instrument, MarketSnapshot> markets,
                                LocalDate tradeDate) {
        List<Position> remaining = new ArrayList<>(account.positions());
        BigDecimal equity = snapshot.equity();
        BigDecimal maintenance = snapshot.maintenanceMargin();
        BigDecimal initialGap = Money.money(maintenance.subtract(equity));

        List<LiquidationStep> steps = new ArrayList<>();
        int sequence = 0;

        while (equity.compareTo(targetOf(maintenance)) < 0 && !remaining.isEmpty()) {
            MarginReport currentMargin = marginService.calculate(remaining, markets, tradeDate);
            Position candidate = pickPosition(remaining, currentMargin, markets, tradeDate);
            MarketSnapshot market = markets.get(candidate.instrument());
            BigDecimal fillPrice = config.fillPolicy().fillPrice(candidate, market);

            // 增量平仓盈亏：相对当日结算价（持仓浮盈已在权益中，避免重复计算）
            BigDecimal priceDiff = fillPrice.subtract(market.settlementPrice())
                    .multiply(candidate.instrument().product().multiplier());
            if (candidate.side() == Side.SHORT) {
                priceDiff = priceDiff.negate();
            }
            BigDecimal stepPnl = Money.money(priceDiff);
            BigDecimal stepFee = Money.money(candidate.instrument().product().feePerLot());

            List<Position> after = closeOneLot(remaining, candidate);
            MarginReport afterMargin = marginService.calculate(after, markets, tradeDate);
            BigDecimal equityAfter = Money.money(equity.add(stepPnl).subtract(stepFee));
            BigDecimal maintenanceAfter = Money.money(
                    afterMargin.exchangeMarginOccupied().multiply(maintenanceFactor));
            BigDecimal target = targetOf(maintenanceAfter);
            boolean recovered = equityAfter.compareTo(target) >= 0;

            sequence++;
            steps.add(new LiquidationStep(
                    sequence,
                    candidate.instrument().contractCode(),
                    candidate.side(), 1, fillPrice, stepPnl, stepFee,
                    equityAfter,
                    afterMargin.exchangeMarginOccupied(),
                    afterMargin.companyMarginOccupied(),
                    maintenanceAfter, target, recovered,
                    explainPick(candidate, currentMargin, markets, tradeDate)));

            remaining = after;
            equity = equityAfter;
            maintenance = maintenanceAfter;
        }

        RiskStatus finalStatus;
        String summary;
        int totalLots = steps.stream().mapToInt(LiquidationStep::lots).sum();
        if (equity.compareTo(BigDecimal.ZERO) < 0) {
            finalStatus = RiskStatus.INSOLVENT;
            summary = String.format("累计平仓%d手后权益为负(%.2f元)，客户资不抵债，需启动追保/穿仓处置",
                    totalLots, equity);
        } else if (equity.compareTo(maintenance) < 0) {
            finalStatus = RiskStatus.FORCE_LIQUIDATION;
            summary = String.format("全部持仓(%d手)平完后权益%.2f仍低于维持标准%.2f，缺口%.2f元",
                    totalLots, equity, maintenance, maintenance.subtract(equity));
        } else {
            finalStatus = RiskStatus.NORMAL;
            summary = String.format("平仓%d手后权益恢复至%.2f ≥ 维持标准%.2f，风险解除",
                    totalLots, equity, maintenance);
        }

        return new LiquidationPlan(
                account.clientId(), snapshot.equity(), snapshot.maintenanceMargin(),
                initialGap, config.fillPolicy().displayName(), List.copyOf(steps),
                totalLots, equity, maintenance, finalStatus, summary);
    }

    private BigDecimal targetOf(BigDecimal maintenance) {
        return Money.money(maintenance.multiply(config.targetFactor()));
    }

    private List<Position> closeOneLot(List<Position> positions, Position target) {
        List<Position> next = new ArrayList<>(positions.size());
        boolean reduced = false;
        for (Position p : positions) {
            if (!reduced && p.instrument().equals(target.instrument()) && p.side() == target.side()) {
                if (p.lots() > 1) {
                    next.add(p.withLots(p.lots() - 1));
                }
                reduced = true;
            } else {
                next.add(p);
            }
        }
        return next;
    }

    /**
     * 按配置优先级选择下一条平仓腿（max 比较器 = 越优先越靠前）。
     * 顺序：浮亏最大 → 单手公司保证金最高 → 最临近交割月 → 合约代码兜底，
     * 各开关可通过 {@link LiquidationConfig} 关闭对应层级。
     */
    private Position pickPosition(List<Position> positions, MarginReport margin,
                                  Map<Instrument, MarketSnapshot> markets, LocalDate tradeDate) {
        return positions.stream()
                .max(buildComparator(margin, markets, tradeDate))
                .orElseThrow(() -> new IllegalStateException("无持仓可平"));
    }

    private Comparator<Position> buildComparator(MarginReport margin,
                                                 Map<Instrument, MarketSnapshot> markets,
                                                 LocalDate tradeDate) {
        // 兜底：合约代码 + 方向，保证比较器全序、结果稳定可复现
        Comparator<Position> chained = Comparator
                .comparing((Position p) -> p.instrument().contractCode())
                .thenComparing(p -> p.side().name());

        if (config.preferNearDelivery()) {
            // 距最后交易日天数越少越优先 → 对天数取反
            chained = Comparator.comparing((Position p) -> -p.instrument().daysToLastTrade(tradeDate))
                    .thenComparing(chained);
        }
        if (config.preferHighMargin()) {
            chained = Comparator.comparing((Position p) -> perLotCompanyMargin(p, margin))
                    .thenComparing(chained);
        }
        if (config.preferLossMaking()) {
            // 浮亏最大 = 单手浮盈亏最小 → 对浮盈亏取反
            chained = Comparator.comparing((Position p) -> floatingPnlPerLot(p, markets).negate())
                    .thenComparing(chained);
        }
        return chained;
    }

    private String explainPick(Position p, MarginReport margin,
                               Map<Instrument, MarketSnapshot> markets, LocalDate tradeDate) {
        MarketSnapshot m = markets.get(p.instrument());
        BigDecimal pnlPerLot = floatingPnlPerLot(p, markets);
        return String.format("单手浮盈亏%.2f元(%s), 单手公司保证金%.2f元, 距最后交易日%d天",
                pnlPerLot, pnlPerLot.signum() < 0 ? "浮亏优先" : "浮盈",
                perLotCompanyMargin(p, margin),
                p.instrument().daysToLastTrade(tradeDate));
    }

    private BigDecimal floatingPnlPerLot(Position p, Map<Instrument, MarketSnapshot> markets) {
        MarketSnapshot m = markets.get(p.instrument());
        BigDecimal diff = m.settlementPrice().subtract(m.prevSettlementPrice())
                .multiply(p.instrument().product().multiplier());
        return p.side() == Side.LONG ? diff : diff.negate();
    }

    private BigDecimal perLotCompanyMargin(Position p, MarginReport margin) {
        for (LegMargin leg : margin.legMargins()) {
            if (leg.contractCode().equals(p.instrument().contractCode()) && leg.side() == p.side()) {
                return leg.companyPerLot();
            }
        }
        throw new IllegalStateException("保证金明细缺少持仓腿: " + p.instrument().contractCode());
    }
}
