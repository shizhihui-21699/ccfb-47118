package com.futures.risk.margin;

import java.math.BigDecimal;
import java.util.List;

/**
 * 同品种跨月对锁净收结果。
 *
 * <p>配对部分按多空两边中保证金较高的一边单边收取，较低一边豁免；
 * 未配对手数（跨月敞口净额）全额收取。</p>
 *
 * @param productCode          品种代码
 * @param longLots             多头总手数（跨月合计）
 * @param shortLots            空头总手数（跨月合计）
 * @param pairedLots           成功对锁手数
 * @param exchangeSaving       对锁豁免的交易所保证金
 * @param companySaving        对锁豁免的公司保证金
 * @param pairDetails          逐笔配对明细
 */
public record LockedNetting(
        String productCode,
        int longLots,
        int shortLots,
        int pairedLots,
        BigDecimal exchangeSaving,
        BigDecimal companySaving,
        List<PairDetail> pairDetails
) {

    /**
     * 一笔跨月对锁配对。
     *
     * @param longContract   多头合约
     * @param shortContract  空头合约
     * @param lots           配对手数
     * @param chargedSide    实际收取保证金的一边（取单手保证金较高者；相等时取多头）
     * @param exchangeCharged 该配对实收交易所保证金
     * @param companyCharged  该配对实收公司保证金
     * @param exchangeSaving  该配对豁免的交易所保证金
     * @param companySaving   该配对豁免的公司保证金
     */
    public record PairDetail(
            String longContract,
            String shortContract,
            int lots,
            com.futures.risk.domain.Side chargedSide,
            BigDecimal exchangeCharged,
            BigDecimal companyCharged,
            BigDecimal exchangeSaving,
            BigDecimal companySaving
    ) {
    }
}
