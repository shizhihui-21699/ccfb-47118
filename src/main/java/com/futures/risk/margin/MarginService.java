package com.futures.risk.margin;

import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;
import com.futures.risk.domain.Side;
import com.futures.risk.rules.MarginRuleEngine;
import com.futures.risk.rules.MarginRuleEngine.RateEvaluation;
import com.futures.risk.util.Money;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 保证金计算服务。
 *
 * <ol>
 *   <li>规则引擎合成每条持仓腿的交易所/公司保证金率；</li>
 *   <li>按「结算价 × 乘数 × 手数 × 率」计算全额口径腿保证金；</li>
 *   <li>同品种跨月多空对锁：两腿单手保证金较高者单边收取，较低者豁免，
 *       贪心配对（单手保证金高的腿优先配对），未配对敞口全额收取；</li>
 *   <li>汇总实收交易所/公司保证金。</li>
 * </ol>
 */
public final class MarginService {

    private final MarginRuleEngine ruleEngine;

    public MarginService(MarginRuleEngine ruleEngine) {
        this.ruleEngine = ruleEngine;
    }

    public MarginReport calculate(List<Position> positions,
                                  Map<Instrument, MarketSnapshot> markets,
                                  java.time.LocalDate tradeDate) {
        List<RateEvaluation> evaluations = ruleEngine.evaluateAll(positions, markets, tradeDate);

        List<LegMargin> legs = new ArrayList<>(evaluations.size());
        BigDecimal grossExchange = BigDecimal.ZERO;
        BigDecimal grossCompany = BigDecimal.ZERO;

        for (RateEvaluation ev : evaluations) {
            Position p = findPosition(positions, ev);
            BigDecimal price = markets.get(ev.instrument()).settlementPrice();
            BigDecimal notional = price.multiply(ev.instrument().product().multiplier())
                    .multiply(BigDecimal.valueOf(p.lots()));
            BigDecimal exMargin = Money.money(notional.multiply(ev.exchangeRate()));
            BigDecimal coMargin = Money.money(notional.multiply(ev.companyRate()));
            legs.add(new LegMargin(
                    ev.instrument().contractCode(),
                    ev.instrument().product().code(),
                    ev.side(), p.lots(), price,
                    ev.exchangeRate(), ev.companyRate(), exMargin, coMargin));
            grossExchange = grossExchange.add(exMargin);
            grossCompany = grossCompany.add(coMargin);
        }

        Map<String, LockedNetting> nettings = netByProduct(legs);
        BigDecimal exSavingTotal = BigDecimal.ZERO;
        BigDecimal coSavingTotal = BigDecimal.ZERO;
        for (LockedNetting n : nettings.values()) {
            exSavingTotal = exSavingTotal.add(n.exchangeSaving());
            coSavingTotal = coSavingTotal.add(n.companySaving());
        }

        return new MarginReport(
                List.copyOf(legs),
                Map.copyOf(nettings),
                Money.money(grossExchange),
                Money.money(grossCompany),
                Money.money(grossExchange.subtract(exSavingTotal)),
                Money.money(grossCompany.subtract(coSavingTotal)),
                Money.money(exSavingTotal),
                Money.money(coSavingTotal));
    }

    /**
     * 同品种跨月对锁净收。
     *
     * <p>维护多/空两个工作队列（按单手公司保证金降序），每次取队首配对一手：
     * 实收取两腿单手保证金较大者，豁免较小者；单手保证金相等时取多头一边收取。
     * 队列一侧耗尽后，剩余腿不再配对，全额计入。</p>
     */
    private Map<String, LockedNetting> netByProduct(List<LegMargin> legs) {
        Map<String, List<LegMargin>> byProduct = new LinkedHashMap<>();
        for (LegMargin leg : legs) {
            byProduct.computeIfAbsent(leg.productCode(), k -> new ArrayList<>()).add(leg);
        }
        Map<String, LockedNetting> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<LegMargin>> entry : byProduct.entrySet()) {
            List<LegMargin> productLegs = entry.getValue();
            List<WorkLeg> longs = new ArrayList<>();
            List<LegMargin> shorts = new ArrayList<>();
            int longLots = 0;
            int shortLots = 0;
            for (LegMargin leg : productLegs) {
                if (leg.side() == Side.LONG) {
                    longs.add(new WorkLeg(leg));
                    longLots += leg.lots();
                } else {
                    shorts.add(leg);
                    shortLots += leg.lots();
                }
            }
            if (longs.isEmpty() || shorts.isEmpty()) {
                continue;
            }
            Comparator<WorkLeg> byPerLotDesc = Comparator
                    .comparing((WorkLeg w) -> w.leg.companyPerLot()).reversed()
                    .thenComparing(w -> w.leg.contractCode());
            longs.sort(byPerLotDesc);
            shorts.sort(Comparator.comparing((LegMargin l) -> l.companyPerLot()).reversed()
                    .thenComparing(LegMargin::contractCode));

            List<LockedNetting.PairDetail> details = new ArrayList<>();
            BigDecimal exSaving = BigDecimal.ZERO;
            BigDecimal coSaving = BigDecimal.ZERO;
            int paired = 0;
            int si = 0;
            int sRemain = shorts.get(0).lots();

            for (WorkLeg longLeg : longs) {
                int lRemain = longLeg.remaining;
                while (lRemain > 0 && si < shorts.size()) {
                    LegMargin shortLeg = shorts.get(si);
                    int match = Math.min(lRemain, sRemain);

                    boolean chargeLong = longLeg.leg.companyPerLot()
                            .compareTo(shortLeg.companyPerLot()) >= 0;
                    Side chargedSide = chargeLong ? Side.LONG : Side.SHORT;
                    BigDecimal exPerLotCharge = chargeLong
                            ? longLeg.leg.exchangePerLot() : shortLeg.exchangePerLot();
                    BigDecimal coPerLotCharge = chargeLong
                            ? longLeg.leg.companyPerLot() : shortLeg.companyPerLot();
                    BigDecimal exPerLotSave = chargeLong
                            ? shortLeg.exchangePerLot() : longLeg.leg.exchangePerLot();
                    BigDecimal coPerLotSave = chargeLong
                            ? shortLeg.companyPerLot() : longLeg.leg.companyPerLot();

                    BigDecimal lotsBd = BigDecimal.valueOf(match);
                    BigDecimal exCharged = Money.money(exPerLotCharge.multiply(lotsBd));
                    BigDecimal coCharged = Money.money(coPerLotCharge.multiply(lotsBd));
                    BigDecimal exSaved = Money.money(exPerLotSave.multiply(lotsBd));
                    BigDecimal coSaved = Money.money(coPerLotSave.multiply(lotsBd));

                    details.add(new LockedNetting.PairDetail(
                            longLeg.leg.contractCode(), shortLeg.contractCode(), match,
                            chargedSide, exCharged, coCharged, exSaved, coSaved));
                    exSaving = exSaving.add(exSaved);
                    coSaving = coSaving.add(coSaved);
                    paired += match;
                    lRemain -= match;
                    sRemain -= match;
                    if (sRemain == 0) {
                        si++;
                        if (si < shorts.size()) {
                            sRemain = shorts.get(si).lots();
                        }
                    }
                }
                longLeg.remaining = lRemain;
            }

            if (paired > 0) {
                result.put(entry.getKey(), new LockedNetting(
                        entry.getKey(), longLots, shortLots, paired,
                        Money.money(exSaving), Money.money(coSaving), List.copyOf(details)));
            }
        }
        return result;
    }

    private Position findPosition(List<Position> positions, RateEvaluation ev) {
        for (Position p : positions) {
            if (p.instrument().equals(ev.instrument()) && p.side() == ev.side()) {
                return p;
            }
        }
        throw new IllegalStateException("找不到评估结果对应的持仓: " + ev.instrument().contractCode());
    }

    /** 配对过程中的可变工作腿（记录剩余未配对手数）。 */
    private static final class WorkLeg {
        private final LegMargin leg;
        private int remaining;

        private WorkLeg(LegMargin leg) {
            this.leg = leg;
            this.remaining = leg.lots();
        }
    }
}
