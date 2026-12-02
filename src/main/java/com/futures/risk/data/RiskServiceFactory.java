package com.futures.risk.data;

import com.futures.risk.liquidation.LiquidationConfig;
import com.futures.risk.liquidation.LiquidationService;
import com.futures.risk.m2m.MarkToMarketService;
import com.futures.risk.m2m.RiskAssessmentService;
import com.futures.risk.margin.MarginService;
import com.futures.risk.rules.LimitBoardRule;
import com.futures.risk.rules.MarginAdjustmentRule;
import com.futures.risk.rules.MarginRuleEngine;

import java.math.BigDecimal;
import java.util.List;

/**
 * 风控服务装配：规则注册与服务依赖注入统一在此完成，进程内单例复用。
 */
public final class RiskServiceFactory {

    private static volatile MarginRuleEngine engine;
    private static volatile MarginService marginService;
    private static volatile MarkToMarketService mtmService;
    private static volatile RiskAssessmentService assessmentService;

    private RiskServiceFactory() {
    }

    /** 规则引擎：交割月分阶段提保 + 超仓加收 + 连续涨跌停扩板提保。 */
    public static MarginRuleEngine ruleEngine() {
        if (engine == null) {
            synchronized (RiskServiceFactory.class) {
                if (engine == null) {
                    List<MarginAdjustmentRule> rules = List.of(
                            ReferenceData.jcDeliveryRule(),
                            ReferenceData.ydDeliveryRule(),
                            ReferenceData.tcDeliveryRule(),
                            ReferenceData.jcSizeRule(),
                            ReferenceData.ydSizeRule(),
                            new LimitBoardRule());
                    engine = new MarginRuleEngine(rules);
                }
            }
        }
        return engine;
    }

    public static MarginService marginService() {
        if (marginService == null) {
            marginService = new MarginService(ruleEngine());
        }
        return marginService;
    }

    public static MarkToMarketService mtmService() {
        if (mtmService == null) {
            mtmService = new MarkToMarketService();
        }
        return mtmService;
    }

    public static RiskAssessmentService assessmentService() {
        if (assessmentService == null) {
            assessmentService = RiskAssessmentService.withDefaults(mtmService(), marginService());
        }
        return assessmentService;
    }

    public static LiquidationService liquidationService(LiquidationConfig config,
                                                        BigDecimal maintenanceFactor) {
        return new LiquidationService(marginService(), config, maintenanceFactor);
    }

    public static LiquidationService liquidationService() {
        return LiquidationService.withDefaults(marginService());
    }
}
