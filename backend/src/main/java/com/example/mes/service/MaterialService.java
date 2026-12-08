package com.example.mes.service;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mes.common.BusinessException;
import com.example.mes.dto.MaterialQueryDTO;
import com.example.mes.dto.MaterialSaveDTO;
import com.example.mes.entity.Bom;
import com.example.mes.entity.Material;
import com.example.mes.mapper.BomMapper;
import com.example.mes.mapper.MaterialMapper;
import com.example.mes.vo.PageVO;

import lombok.RequiredArgsConstructor;

/**
 * 物料主数据服务。
 */
@Service
@RequiredArgsConstructor
public class MaterialService {

    private final MaterialMapper materialMapper;
    private final BomMapper bomMapper;

    public PageVO<Material> page(MaterialQueryDTO query) {
        LambdaQueryWrapper<Material> w = new LambdaQueryWrapper<Material>()
                .eq(StringUtils.hasText(query.getMaterialGroup()), Material::getMaterialGroup, query.getMaterialGroup())
                .eq(StringUtils.hasText(query.getProcurementType()), Material::getProcurementType, query.getProcurementType())
                .and(StringUtils.hasText(query.getKeyword()), q -> q
                        .like(Material::getMaterialCode, query.getKeyword())
                        .or().like(Material::getMaterialName, query.getKeyword())
                        .or().like(Material::getSpecification, query.getKeyword()))
                .orderByAsc(Material::getMaterialCode);
        return PageVO.of(materialMapper.selectPage(new Page<>(query.getPage(), query.getSize()), w));
    }

    public Material getByCode(String code) {
        Material m = findByCode(code);
        if (m == null) {
            throw BusinessException.notFound("物料不存在: " + code);
        }
        return m;
    }

    public Material findByCode(String code) {
        return materialMapper.selectOne(new LambdaQueryWrapper<Material>().eq(Material::getMaterialCode, code));
    }

    @Transactional
    public Material create(MaterialSaveDTO dto) {
        checkGroupPrefix(dto);
        if (findByCode(dto.getMaterialCode()) != null) {
            throw BusinessException.conflict("物料编码已存在: " + dto.getMaterialCode());
        }
        Material m = new Material();
        BeanUtils.copyProperties(dto, m);
        materialMapper.insert(m);
        return getByCode(m.getMaterialCode());
    }

    @Transactional
    public Material update(String code, MaterialSaveDTO dto) {
        Material existing = getByCode(code);
        if (!code.equals(dto.getMaterialCode())) {
            throw BusinessException.badRequest("物料编码不允许修改（停用编码不复用）");
        }
        checkGroupPrefix(dto);
        BeanUtils.copyProperties(dto, existing, "id", "createTime", "updateTime");
        materialMapper.updateById(existing);
        return getByCode(code);
    }

    @Transactional
    public void delete(String code) {
        Material existing = getByCode(code);
        Long refs = bomMapper.selectCount(new LambdaQueryWrapper<Bom>()
                .eq(Bom::getComponentCode, code).or().eq(Bom::getParentCode, code));
        if (refs > 0) {
            throw BusinessException.conflict("物料 " + code + " 已被 " + refs + " 条 BOM 引用，不能删除");
        }
        materialMapper.deleteById(existing.getId());
    }

    /** 模板规则：类别码必须与编码前缀一致 */
    private void checkGroupPrefix(MaterialSaveDTO dto) {
        String prefix = dto.getMaterialCode().substring(0, dto.getMaterialCode().indexOf('-'));
        if (!prefix.equals(dto.getMaterialGroup())) {
            throw BusinessException.badRequest("类别码 " + dto.getMaterialGroup() + " 与编码前缀 " + prefix + " 不一致");
        }
    }
}
