package com.example.mes.mapper;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.example.mes.vo.MaterialStockVO;

/** 物料库存台账 mes_material_stock（注解 SQL）。 */
public interface MaterialStockMapper {

    String COLUMNS = "s.material_code AS materialCode, m.material_name AS materialName, m.base_uom AS baseUom, "
            + "s.stock_qty AS stockQty, s.last_change AS lastChange, s.last_remark AS lastRemark, s.update_time AS updateTime";

    @Select("SELECT " + COLUMNS + " FROM mes_material_stock s JOIN mes_material m ON m.material_code = s.material_code "
            + "ORDER BY s.material_code")
    List<MaterialStockVO> findAll();

    @Select("<script>SELECT " + COLUMNS + " FROM mes_material_stock s JOIN mes_material m ON m.material_code = s.material_code "
            + "WHERE s.material_code IN <foreach collection='codes' item='c' open='(' separator=',' close=')'>#{c}</foreach>"
            + " ORDER BY s.material_code</script>")
    List<MaterialStockVO> findByCodes(@Param("codes") Collection<String> codes);

    @Select("SELECT stock_qty FROM mes_material_stock WHERE material_code = #{code} FOR UPDATE")
    BigDecimal lockQty(String code);

    @Insert("INSERT INTO mes_material_stock (material_code, stock_qty, last_change, last_remark) "
            + "VALUES (#{code}, #{qty}, #{change}, #{remark})")
    int insert(@Param("code") String code, @Param("qty") BigDecimal qty,
               @Param("change") BigDecimal change, @Param("remark") String remark);

    @Update("UPDATE mes_material_stock SET stock_qty = #{qty}, last_change = #{change}, last_remark = #{remark}, "
            + "update_time = CURRENT_TIMESTAMP WHERE material_code = #{code}")
    int update(@Param("code") String code, @Param("qty") BigDecimal qty,
               @Param("change") BigDecimal change, @Param("remark") String remark);
}
