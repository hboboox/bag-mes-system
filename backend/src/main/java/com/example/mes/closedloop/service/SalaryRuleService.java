
package com.example.mes.closedloop.service;

import com.example.mes.closedloop.dto.SalaryRuleRequest;
import com.example.mes.closedloop.enums.SalaryPayMode;
import com.example.mes.closedloop.mapper.SalaryRuleMapper;
import com.example.mes.closedloop.vo.SalaryRuleView;
import com.example.mes.scheduling.exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SalaryRuleService {
  private final SalaryRuleMapper rules;

  public SalaryRuleService(SalaryRuleMapper rules) {
    this.rules = rules;
  }

  public List<SalaryRuleView> list(String code, String operation, Boolean enabled, int limit, int offset) {
    return rules.list(code == null ? null : normalizeCode(code, 50),
        operation == null ? null : normalizeCode(operation, 40), enabled, limit, offset);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public SalaryRuleView create(SalaryRuleRequest request) {
    validate(request);
    String code = normalizeCode(request.ruleCode(), 50);
    String operation = request.operationCode() == null ? null : normalizeCode(request.operationCode(), 40);
    if (operation != null && rules.countOperations(operation) == 0) {
      throw BusinessException.invalid("工序代码不存在：" + operation);
    }
    List<Integer> versions = rules.lockVersions(code);
    int version = versions.isEmpty() ? 1 : Math.addExact(versions.getLast(), 1);
    BigDecimal deduction = request.defectDeductPrice() == null ? BigDecimal.ZERO : request.defectDeductPrice();
    rules.insert(code, version, operation, deduction, request);
    return rules.findVersion(code, version);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public SalaryRuleView enable(long id) {
    SalaryRuleView rule = lockRuleFamily(id);
    rules.disableOtherVersions(rule.ruleCode(), id);
    rules.enable(id);
    return rules.find(id);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public SalaryRuleView disable(long id) {
    lockRuleFamily(id);
    rules.disable(id);
    return rules.find(id);
  }

  private SalaryRuleView lockRuleFamily(long id) {
    SalaryRuleView rule = rules.find(id);
    if (rule == null) {
      throw BusinessException.notFound("薪资规则版本");
    }
    rules.lockVersions(rule.ruleCode());
    return rule;
  }

  private static void validate(SalaryRuleRequest request) {
    if (request.payMode() != SalaryPayMode.TIME && request.piecePrice() == null) {
      throw BusinessException.invalid("计件或混合模式必须提供计件单价");
    }
    if (request.payMode() != SalaryPayMode.PIECE && request.hourlyRate() == null) {
      throw BusinessException.invalid("计时或混合模式必须提供计时费率");
    }
    LocalDateTime effectiveFrom = request.effectiveFrom();
    if (effectiveFrom.getYear() < 1000 || effectiveFrom.getYear() > 9999
        || effectiveFrom.getNano() % 1_000_000 != 0) {
      throw BusinessException.invalid("规则生效时间超出数据库日期范围或毫秒精度");
    }
  }

  private static String normalizeCode(String code, int maxLength) {
    String normalized = code.strip().toUpperCase(Locale.ROOT);
    if (normalized.isEmpty() || normalized.length() > maxLength) {
      throw BusinessException.invalid("规则或工序代码为空或超出长度限制");
    }
    return normalized;
  }
}
