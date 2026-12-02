package com.futures.risk.m2m;

import com.futures.risk.domain.ClientAccount;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.margin.MarginReport;
import com.futures.risk.margin.MarginService;
import com.futures.risk.util.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * 账户风险评估服务：串联盯市盈亏、保证金计算，产出账户快照与风险分级。
 */
public final class RiskAssessmentService {

    /** 风险度达到该值发出追保通知（默认 100%）。 */
    private final BigDecimal marginCallRatio;
    /** 维持保证金系数：维持标准 = 交易所保证金占用 × 该系数（默认 1.0）。 */
    private final BigDecimal maintenanceFactor;
    private final MarkToMarketService mtmService;
    private final MarginService marginService;

    public RiskAssessmentService(MarkToMarketService mtmService,
                                 MarginService marginService,
                                 BigDecimal marginCallRatio,
                                 BigDecimal maintenanceFactor) {
        this.mtmService = mtmService;
        this.marginService = marginService;
        this.marginCallRatio = marginCallRatio;
        this.maintenanceFactor = maintenanceFactor;
    }

    public static RiskAssessmentService withDefaults(MarkToMarketService mtm, MarginService margin) {
        return new RiskAssessmentService(mtm, margin, BigDecimal.ONE, BigDecimal.ONE);
    }

    public AccountSnapshot assess(ClientAccount account,
                                  Map<Instrument, MarketSnapshot> markets,
                                  LocalDate tradeDate) {
        MarkToMarketService.MtmResult mtm =
                mtmService.evaluate(account.positions(), markets, tradeDate);
        BigDecimal realized = mtmService.realizedPnl(account.closedTrades());
        BigDecimal fees = mtmService.feesOf(account.closedTrades(), account.positions());

        MarginReport margin = marginService.calculate(account.positions(), markets, tradeDate);

        BigDecimal equity = Money.money(account.prevEquity()
                .add(realized)
                .add(mtm.floatingPnl())
                .subtract(fees));
        BigDecimal maintenance = Money.money(
                margin.exchangeMarginOccupied().multiply(maintenanceFactor));
        BigDecimal available = Money.money(equity
                .subtract(margin.companyMarginOccupied())
                .subtract(account.frozenMargin()));
        BigDecimal riskRatio = Money.divideOrZero(
                margin.companyMarginOccupied(), equity);

        RiskStatus status;
        String reason;
        if (equity.compareTo(BigDecimal.ZERO) < 0) {
            status = RiskStatus.INSOLVENT;
            reason = String.format("客户权益为负(%.2f元)，资不抵债", equity);
        } else if (equity.compareTo(maintenance) < 0) {
            status = RiskStatus.FORCE_LIQUIDATION;
            reason = String.format("权益%.2f < 维持保证金%.2f，缺口%.2f元",
                    equity, maintenance, maintenance.subtract(equity));
        } else if (riskRatio.compareTo(marginCallRatio) >= 0) {
            status = RiskStatus.MARGIN_CALL;
            reason = String.format("风险度%.2f%% ≥ 追保线%.2f%%，通知追加保证金",
                    riskRatio.movePointRight(2), marginCallRatio.movePointRight(2));
        } else {
            status = RiskStatus.NORMAL;
            reason = String.format("风险度%.2f%%，权益高于维持标准", riskRatio.movePointRight(2));
        }

        return new AccountSnapshot(
                account.clientId(), account.clientName(),
                account.prevEquity(), realized, mtm.floatingPnl(), fees, equity,
                margin, maintenance, available, riskRatio, status, reason);
    }
}
