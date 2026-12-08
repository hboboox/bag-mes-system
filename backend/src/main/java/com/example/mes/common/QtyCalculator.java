package com.example.mes.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 用量计算工具。统一使用 BigDecimal + HALF_UP，与 Excel ROUND 结果一致，杜绝 double 误差。
 */
public final class QtyCalculator {

    /** 含损耗用量保留位数，对应模板公式 ROUND(...,3) */
    public static final int QTY_SCALE = 3;

    private QtyCalculator() {
    }

    /** 含损耗用量 = ROUND(单位用量 × (1 + 损耗率), 3) */
    public static BigDecimal withLoss(BigDecimal qtyPer, BigDecimal lossRate) {
        if (qtyPer == null) {
            throw new IllegalArgumentException("单位用量不能为空");
        }
        BigDecimal rate = lossRate == null ? BigDecimal.ZERO : lossRate;
        return qtyPer.multiply(BigDecimal.ONE.add(rate)).setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }
}
