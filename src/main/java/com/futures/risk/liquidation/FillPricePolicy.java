package com.futures.risk.liquidation;

import com.futures.risk.domain.Instrument;
import com.futures.risk.domain.MarketSnapshot;
import com.futures.risk.domain.Position;

import java.math.BigDecimal;

/**
 * 强平预估成交价策略。成交价直接决定平仓盈亏与释放后的权益，是强平测算的关键假设。
 */
public interface FillPricePolicy {

    /**
     * @param position 拟平仓持仓
     * @param market   当日行情
     * @return 预估平仓成交价
     */
    BigDecimal fillPrice(Position position, MarketSnapshot market);

    /** 策略名称（报告展示用）。 */
    String displayName();

    /**
     * 按当日结算价成交（常规口径，假定流动性充足）。
     */
    static FillPricePolicy settlementPrice() {
        return new FillPricePolicy() {
            @Override
            public BigDecimal fillPrice(Position position, MarketSnapshot market) {
                return market.settlementPrice();
            }

            @Override
            public String displayName() {
                return "按当日结算价";
            }
        };
    }

    /**
     * 按最不利停板价成交的保守口径：平多按跌停价、平空按涨停价，
     * 幅度取扩板后的下一交易日涨跌幅；未封板时等价于结算价上下一个板的压力价。
     */
    static FillPricePolicy worstLimitPrice() {
        return new FillPricePolicy() {
            @Override
            public BigDecimal fillPrice(Position position, MarketSnapshot market) {
                Instrument ins = position.instrument();
                BigDecimal base = market.settlementPrice();
                BigDecimal range = market.limitState().isAtLimit() && ins.limitRule() != null
                        ? expandedRange(ins, market)
                        : ins.baseLimitRatio();
                BigDecimal adverse = position.side() == com.futures.risk.domain.Side.LONG
                        ? BigDecimal.ONE.subtract(range)
                        : BigDecimal.ONE.add(range);
                return base.multiply(adverse);
            }

            private BigDecimal expandedRange(Instrument ins, MarketSnapshot market) {
                var state = market.limitState();
                var tier = ins.limitRule().tierFor(state.consecutiveLimitDays(), state.limitDirection());
                return tier == null ? ins.baseLimitRatio() : tier.limitRatio();
            }

            @Override
            public String displayName() {
                return "按最不利停板价(保守)";
            }
        };
    }
}
