package com.example.mes.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.example.mes.closedloop.service.MaterialAvailabilityService;
import com.example.mes.common.BusinessException;
import com.example.mes.dto.StockAdjustDTO;
import com.example.mes.mapper.MaterialStockMapper;
import com.example.mes.vo.MaterialStockVO;

import lombok.RequiredArgsConstructor;

/**
 * 物料库存台账：入库（IN）与盘点调整（SET）。
 * 齐套校验只读库存、不扣减（课程范围内不做预留/领料出库），见 ADR-013。
 */
@Service
@RequiredArgsConstructor
public class MaterialStockService {

    private final MaterialStockMapper stockMapper;
    private final MaterialService materialService;
    private final MaterialAvailabilityService availability;

    public List<MaterialStockVO> list(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return stockMapper.findAll();
        }
        return stockMapper.findByCodes(codes.stream().map(c -> c.strip().toUpperCase(Locale.ROOT)).distinct().toList());
    }

    @Transactional
    public MaterialStockVO adjust(String materialCode, StockAdjustDTO dto) {
        String code = materialService.getByCode(materialCode).getMaterialCode();
        BigDecimal qty = dto.getQty().setScale(3, RoundingMode.HALF_UP);
        boolean inbound = "IN".equals(dto.getMode());
        if (inbound && qty.signum() <= 0) {
            throw BusinessException.badRequest("入库数量必须大于 0");
        }
        String remark = StringUtils.hasText(dto.getRemark()) ? dto.getRemark().strip()
                : (inbound ? "采购入库" : "盘点调整");

        BigDecimal current = stockMapper.lockQty(code);
        if (current == null) {
            try {
                stockMapper.insert(code, qty, qty, remark);
            } catch (DuplicateKeyException race) {
                // 并发首次入库：另一事务已插入，改为加锁后更新
                current = stockMapper.lockQty(code);
            }
        }
        if (current != null) {
            BigDecimal target = inbound ? current.add(qty) : qty;
            stockMapper.update(code, target, target.subtract(current), remark);
        }
        MaterialStockVO vo = stockMapper.findByCodes(List.of(code)).get(0);
        // 库存变动后复核已齐套未排产的工单，缺料的降级（ADR-014）；入库不会自动升级，需重新齐套校验
        vo.setDowngradedOrders(availability.revalidateReadyOrders());
        return vo;
    }
}
