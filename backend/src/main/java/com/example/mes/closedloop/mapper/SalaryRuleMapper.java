
package com.example.mes.closedloop.mapper;

import com.example.mes.closedloop.dto.SalaryRuleRequest;
import com.example.mes.closedloop.vo.SalaryRuleView;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface SalaryRuleMapper {
  String COLUMNS = """
      id, rule_code, rule_name, pay_mode, operation_code, piece_price, hourly_rate, defect_deduct_price,
      version_no, enabled, active_rule_code, effective_from, created_at, updated_at
      """;

  @Select({"<script>", "SELECT ", COLUMNS, " FROM salary_rule", "<where>",
      "<if test='ruleCode != null'> AND rule_code=#{ruleCode}</if>",
      "<if test='operationCode != null'> AND operation_code=#{operationCode}</if>",
      "<if test='enabled != null'> AND enabled=#{enabled}</if>",
      "</where>", " ORDER BY rule_code DESC, version_no DESC LIMIT #{limit} OFFSET #{offset}", "</script>"})
  List<SalaryRuleView> list(@Param("ruleCode") String ruleCode, @Param("operationCode") String operationCode,
      @Param("enabled") Boolean enabled, @Param("limit") int limit, @Param("offset") int offset);

  @Select("SELECT " + COLUMNS + " FROM salary_rule WHERE enabled=TRUE ORDER BY id")
  List<SalaryRuleView> listEnabled();

  @Select("SELECT " + COLUMNS + " FROM salary_rule WHERE id=#{id}")
  SalaryRuleView find(long id);

  @Select("SELECT " + COLUMNS + " FROM salary_rule WHERE rule_code=#{code} AND version_no=#{version}")
  SalaryRuleView findVersion(@Param("code") String code, @Param("version") int version);

  @Select("""
      SELECT version_no FROM salary_rule WHERE rule_code=#{code} ORDER BY version_no FOR UPDATE
      """)
  List<Integer> lockVersions(String code);

  @Select("SELECT COUNT(*) FROM operation WHERE operation_code=#{code}")
  long countOperations(String code);

  @Insert("""
      INSERT INTO salary_rule(rule_code, rule_name, pay_mode, operation_code, piece_price, hourly_rate,
          defect_deduct_price, version_no, enabled, active_rule_code, effective_from)
      VALUES (#{ruleCode}, #{request.ruleName}, #{request.payMode}, #{operationCode}, #{request.piecePrice},
          #{request.hourlyRate}, #{deduction}, #{version}, FALSE, NULL, #{request.effectiveFrom})
      """)
  void insert(@Param("ruleCode") String code, @Param("version") int version,
      @Param("operationCode") String operation, @Param("deduction") BigDecimal deduction,
      @Param("request") SalaryRuleRequest request);

  @Update("""
      UPDATE salary_rule SET enabled=FALSE, active_rule_code=NULL
      WHERE rule_code=#{code} AND enabled=TRUE AND id<>#{id}
      """)
  void disableOtherVersions(@Param("code") String code, @Param("id") long id);

  @Update("UPDATE salary_rule SET enabled=TRUE, active_rule_code=rule_code WHERE id=#{id} AND enabled=FALSE")
  void enable(long id);

  @Update("UPDATE salary_rule SET enabled=FALSE, active_rule_code=NULL WHERE id=#{id} AND enabled=TRUE")
  void disable(long id);
}
