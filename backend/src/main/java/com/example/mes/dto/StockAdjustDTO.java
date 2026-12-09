package com.example.mes.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 库存变动请求。
 * <ul>
 *   <li>mode=IN：采购/生产入库，qty 为入库数量（必须 &gt; 0），在当前库存上累加；</li>
 *   <li>mode=SET：盘点调整，qty 为调整后的库存（可为 0）。</li>
 * </ul>
 */
@Data
public class StockAdjustDTO {

    @NotNull(message = "mode 不能为空")
    @Pattern(regexp = "IN|SET", message = "mode 只能是 IN（入库）或 SET（盘点调整）")
    private String mode;

    @NotNull(message = "数量不能为空")
    @PositiveOrZero(message = "数量不能为负数")
    @DecimalMax(value = "999999999.999", message = "数量过大")
    @Digits(integer = 12, fraction = 3, message = "数量最多保留 3 位小数")
    private BigDecimal qty;

    @Size(max = 255, message = "备注最长 255 字")
    private String remark;
}
