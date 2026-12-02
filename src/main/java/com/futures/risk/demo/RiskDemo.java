package com.futures.risk.demo;

import com.futures.risk.data.DemoData;
import com.futures.risk.data.ReferenceData;
import com.futures.risk.data.RiskServiceFactory;
import com.futures.risk.domain.ClientAccount;
import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.liquidation.LiquidationConfig;
import com.futures.risk.liquidation.LiquidationPlan;
import com.futures.risk.liquidation.LiquidationService;
import com.futures.risk.liquidation.LiquidationStep;
import com.futures.risk.m2m.AccountSnapshot;
import com.futures.risk.m2m.RiskAssessmentService;
import com.futures.risk.m2m.RiskStatus;
import com.futures.risk.margin.LegMargin;
import com.futures.risk.margin.LockedNetting;
import com.futures.risk.margin.MarginReport;
import com.futures.risk.rules.MarginRuleEngine;
import com.futures.risk.rules.MarginRuleEngine.RateEvaluation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 保证金与强平计算服务综合演示。
 *
 * <p>运行：{@code gradle runDemo}（或 {@code gradle run}）。</p>
 */
public final class RiskDemo {

    private static final String LINE = "─".repeat(96);
    private static final String THICK = "═".repeat(96);

    private final MarginRuleEngine engine = RiskServiceFactory.ruleEngine();
    private final RiskAssessmentService assessment = RiskServiceFactory.assessmentService();
    private final Map<Instrument, MarketSnapshot> markets = DemoData.markets();

    public static void main(String[] args) {
        new RiskDemo().run();
    }

    private void run() {
        System.out.println(THICK);
        System.out.println("期货公司保证金与强平计算服务 · 逐日盯市演示（交易日 " + DemoData.TRADE_DATE + "）");
        System.out.println(THICK);
        printRuleBook();
        printRateTable();

        for (ClientAccount account : DemoData.allAccounts()) {
            AccountSnapshot snapshot = assessment.assess(account, markets, DemoData.TRADE_DATE);
            printAccount(account, snapshot);
            if (snapshot.status() == RiskStatus.FORCE_LIQUIDATION
                    || snapshot.status() == RiskStatus.INSOLVENT) {
                printLiquidation(account, snapshot, LiquidationConfig.defaultConfig(), "常规口径");
                printLiquidation(account, snapshot, LiquidationConfig.conservative(), "保守口径(最不利停板价)");
            }
        }
        System.out.println(THICK);
        System.out.println("演示结束。");
    }

    // ------------------------------------------------------------------
    // 规则手册
    // ------------------------------------------------------------------

    private void printRuleBook() {
        System.out.println("\n【一、虚构品种与规则手册】");
        System.out.printf("%-4s%-6s%6s %10s %10s %-28s %-22s%n",
                "品种", "名称", "乘数", "基准率", "公司加收", "交割月分阶段提保", "超仓加收");
        System.out.println(LINE);
        System.out.printf("%-4s%-6s%6d %9s%% %9s%% %-28s %-22s%n",
                "JC", "晶铜", 5, "8", "2", "≤30天10% / ≤15天15% / ≤5天20%", ">100手10%/>200手13%/>400手16%");
        System.out.printf("%-4s%-6s%6d %9s%% %9s%% %-28s %-22s%n",
                "YD", "云豆", 10, "7", "2", "≤20天9% / ≤10天13%", ">200手10%/>400手13%");
        System.out.printf("%-4s%-6s%6d %9s%% %9s%% %-28s %-22s%n",
                "TC", "碳醇", 20, "6", "3", "≤15天12%", "不设超仓加收");
        System.out.println("\n连续涨跌停扩板提保（交易所保证金下限 / 次日涨跌幅）：");
        System.out.println("  JC：第1板 10%/±7% → 第2板 12%/±9% → 第3板 14%/±11%");
        System.out.println("  YD：第1板  9%/±6% → 第2板 11%/±8% → 第3板 13%/±10%");
        System.out.println("  TC：第1板  8%/±8% → 第2板 11%/±10% → 第3板 13%/±12%");
        System.out.println("对锁规则：同品种跨月多空按单手保证金高者单边收取；维持标准 = 交易所保证金(净收后)×1.0");
    }

    // ------------------------------------------------------------------
    // 各合约有效保证金率（全部规则合成结果）
    // ------------------------------------------------------------------

    private void printRateTable() {
        System.out.println("\n【二、当日各合约保证金率合成结果】");
        System.out.printf("%-9s %8s %8s %10s %-30s%n",
                "合约", "交易所率", "公司率", "次日板幅", "命中规则");
        System.out.println(LINE);
        for (Instrument ins : ReferenceData.INSTRUMENTS) {
            RateEvaluation ev = engine.evaluate(new com.futures.risk.rules.MarginRuleContext(
                    ins, markets.get(ins), DemoData.TRADE_DATE,
                    com.futures.risk.domain.Side.LONG, 1, 1));
            String hits = ev.hitReasons().isEmpty() ? "无（取基准率）" : String.join("；", ev.hitReasons());
            System.out.printf("%-9s %7s%% %7s%% %9s%% %s%n",
                    ins.contractCode(),
                    ev.exchangeRate().movePointRight(2).toPlainString(),
                    ev.companyRate().movePointRight(2).toPlainString(),
                    ev.nextLimitRatio().movePointRight(2).toPlainString(),
                    hits);
        }
    }

    // ------------------------------------------------------------------
    // 客户账户报告
    // ------------------------------------------------------------------

    private void printAccount(ClientAccount account, AccountSnapshot s) {
        System.out.println("\n" + THICK);
        System.out.printf("【客户 %s %s】状态：%s%n", s.clientId(), s.clientName(), statusText(s.status()));
        System.out.println(THICK);

        MarginReport m = s.marginReport();
        System.out.println("  持仓腿保证金（全额口径）：");
        System.out.printf("    %-9s %-5s %5s %10s %9s %9s %14s %14s%n",
                "合约", "方向", "手数", "结算价", "交易所率", "公司率", "交易所保证金", "公司保证金");
        for (LegMargin leg : m.legMargins()) {
            System.out.printf("    %-9s %-5s %5d %10s %8s%% %8s%% %,14.2f %,14.2f%n",
                    leg.contractCode(), leg.side() == com.futures.risk.domain.Side.LONG ? "多" : "空",
                    leg.lots(), leg.settlementPrice().toPlainString(),
                    leg.exchangeRate().movePointRight(2).toPlainString(),
                    leg.companyRate().movePointRight(2).toPlainString(),
                    leg.grossExchangeMargin(), leg.grossCompanyMargin());
        }
        System.out.println("  规则命中：");
        for (com.futures.risk.domain.Position p : account.positions()) {
            RateEvaluation ev = engine.evaluate(new com.futures.risk.rules.MarginRuleContext(
                    p.instrument(), markets.get(p.instrument()), DemoData.TRADE_DATE,
                    p.side(), p.lots(), productTotalLots(account, p.instrument())));
            String hits = ev.hitReasons().isEmpty() ? "无加收（取品种基准率）" : String.join("；", ev.hitReasons());
            System.out.printf("    %-9s %-2s %d手: %s%n", p.instrument().contractCode(),
                    p.side() == com.futures.risk.domain.Side.LONG ? "多" : "空",
                    p.lots(), hits);
        }

        if (!m.nettings().isEmpty()) {
            System.out.println("  同品种跨月对锁净收：");
            for (LockedNetting n : m.nettings().values()) {
                System.out.printf("    %s：多%d手/空%d手，配对%d手；豁免交易所保证金%,.2f元、公司保证金%,.2f元%n",
                        n.productCode(), n.longLots(), n.shortLots(), n.pairedLots(),
                        n.exchangeSaving(), n.companySaving());
                for (LockedNetting.PairDetail d : n.pairDetails()) {
                    System.out.printf("      配对 %s(多) × %s(空) %d手 → 按%s单边收取，实收交易所%,.2f/公司%,.2f%n",
                            d.longContract(), d.shortContract(), d.lots(),
                            d.chargedSide() == com.futures.risk.domain.Side.LONG ? "多头腿" : "空头腿",
                            d.exchangeCharged(), d.companyCharged());
                }
            }
        }

        System.out.printf("  保证金合计：全额 交易所%,.2f / 公司%,.2f  →  净收后占用 交易所%,.2f / 公司%,.2f%n",
                m.grossExchangeMargin(), m.grossCompanyMargin(),
                m.exchangeMarginOccupied(), m.companyMarginOccupied());
        System.out.printf("  盯市：平仓盈亏%,.2f，持仓盈亏%,.2f，费用%,.2f；客户权益=%,.2f（期初%,.2f）%n",
                s.realizedPnl(), s.floatingPnl(), s.fees(), s.equity(), s.prevEquity());
        System.out.printf("  维持保证金%,.2f，可用资金%,.2f，风险度%s%%%n",
                s.maintenanceMargin(), s.availableFunds(),
                s.riskRatio().movePointRight(2).toPlainString());
        System.out.println("  判定：" + s.statusReason());
    }

    private void printLiquidation(ClientAccount account, AccountSnapshot snapshot,
                                  LiquidationConfig config, String label) {
        LiquidationService service = RiskServiceFactory.liquidationService(config, BigDecimal.ONE);
        LiquidationPlan plan = service.plan(account, snapshot, markets, DemoData.TRADE_DATE);
        System.out.println("\n  ── 强平测算（" + label + "，" + plan.fillPolicyName() + "）──");
        System.out.printf("     初始缺口 %,.2f 元（维持%,.2f − 权益%,.2f）%n",
                plan.initialGap(), plan.initialMaintenance(), plan.initialEquity());
        if (plan.steps().isEmpty()) {
            System.out.println("     无需平仓。");
            return;
        }
        // 逐手步骤按 合约+方向+成交价 聚合成段展示（完整逐手明细保留在 LiquidationPlan 中可供审计）
        System.out.printf("     %-9s %-4s %6s %10s %12s %14s %14s %14s%n",
                "合约", "方向", "平仓手数", "成交价", "分段平仓盈亏", "分段后权益", "分段后交易所占用", "分段后维持标准");
        int index = 0;
        List<LiquidationStep> steps = plan.steps();
        while (index < steps.size()) {
            LiquidationStep first = steps.get(index);
            int j = index;
            int segLots = 0;
            BigDecimal segPnl = BigDecimal.ZERO;
            while (j < steps.size() && sameSegment(steps.get(j), first)) {
                segLots += steps.get(j).lots();
                segPnl = segPnl.add(steps.get(j).realizedPnl());
                j++;
            }
            LiquidationStep last = steps.get(j - 1);
            System.out.printf("     %-9s %-4s %6d %10s %,12.2f %,14.2f %,14.2f %,14.2f%n",
                    first.contractCode(),
                    first.side() == com.futures.risk.domain.Side.LONG ? "多" : "空",
                    segLots, first.fillPrice().toPlainString(), segPnl,
                    last.equityAfter(), last.exchangeMarginAfter(), last.maintenanceAfter());
            index = j;
        }
        LiquidationStep firstStep = steps.get(0);
        System.out.println("     平仓腿选择依据：" + firstStep.reason());
        System.out.println("  结论：" + plan.summary());
    }

    private boolean sameSegment(LiquidationStep a, LiquidationStep b) {
        return a.contractCode().equals(b.contractCode())
                && a.side() == b.side()
                && a.fillPrice().compareTo(b.fillPrice()) == 0;
    }

    private int productTotalLots(ClientAccount account, Instrument ins) {
        return account.positions().stream()
                .filter(p -> p.instrument().product().equals(ins.product()))
                .mapToInt(com.futures.risk.domain.Position::lots)
                .sum();
    }

    private String statusText(RiskStatus status) {
        return switch (status) {
            case NORMAL -> "正常";
            case MARGIN_CALL -> "追保通知";
            case FORCE_LIQUIDATION -> "触发强平";
            case INSOLVENT -> "资不抵债";
        };
    }
}
