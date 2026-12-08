package com.example.mes.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class QtyCalculatorTest {

    @Test
    void roundsHalfUpToThreeDecimals() {
        // 0.25 × 1.05 = 0.2625 → 0.263（恰在进位边界，与 Excel ROUND 一致）
        assertEquals(new BigDecimal("0.263"), QtyCalculator.withLoss(new BigDecimal("0.25"), new BigDecimal("0.05")));
        assertEquals(new BigDecimal("0.378"), QtyCalculator.withLoss(new BigDecimal("0.35"), new BigDecimal("0.08")));
        assertEquals(new BigDecimal("126.000"), QtyCalculator.withLoss(new BigDecimal("120"), new BigDecimal("0.05")));
        assertEquals(new BigDecimal("0.051"), QtyCalculator.withLoss(new BigDecimal("0.05"), new BigDecimal("0.02")));
    }

    @Test
    void nullLossRateMeansZero() {
        assertEquals(new BigDecimal("1.000"), QtyCalculator.withLoss(BigDecimal.ONE, null));
    }

    @Test
    void nullQtyRejected() {
        assertThrows(IllegalArgumentException.class, () -> QtyCalculator.withLoss(null, BigDecimal.ZERO));
    }
}
