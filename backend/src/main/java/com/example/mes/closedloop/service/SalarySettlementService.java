
package com.example.mes.closedloop.service;

import com.example.mes.closedloop.dto.SalarySettlementRequest;
import com.example.mes.closedloop.enums.SalaryPayMode;
import com.example.mes.closedloop.enums.SettlementStatus;
import com.example.mes.closedloop.mapper.SalaryRuleMapper;
import com.example.mes.closedloop.mapper.SalarySettlementMapper;
import com.example.mes.closedloop.mapper.SalarySettlementMapper.Amounts;
import com.example.mes.closedloop.mapper.SalarySettlementMapper.Report;
import com.example.mes.closedloop.vo.SalaryRuleView;
import com.example.mes.closedloop.vo.SalarySettlementView;
import com.example.mes.closedloop.vo.SalarySettlementView.BatchResult;
import com.example.mes.closedloop.vo.SalarySettlementView.SearchResult;
import com.example.mes.closedloop.vo.SalarySettlementView.SkippedReport;
import com.example.mes.scheduling.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SalarySettlementService {
  private static final Pattern PERIOD = Pattern.compile("[1-9][0-9]{3}-(0[1-9]|1[0-2])");
  private static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59, 999_000_000);
  private static final BigDecimal MONEY_ZERO = new BigDecimal("0.00");
  private static final BigDecimal MONEY_MAX = new BigDecimal("9999999999.99");

  private final SalarySettlementMapper settlements;
  private final SalaryRuleMapper rules;

  public SalarySettlementService(SalarySettlementMapper settlements, SalaryRuleMapper rules) {
    this.settlements = settlements;
    this.rules = rules;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public BatchResult calculate(SalarySettlementRequest request) {
    YearMonth month = period(request.settlePeriod());
    List<Report> candidates = settlements.candidates(month.atDay(1).atStartOfDay(),
        month.atEndOfMonth().atTime(END_OF_DAY), request.workerId());
    Map<String, List<SalaryRuleView>> rulesByOperation = new HashMap<>();
    for (SalaryRuleView rule : rules.listEnabled()) {
      String key = rule.operationCode() == null ? null : operationKey(rule.operationCode());
      rulesByOperation.computeIfAbsent(key, ignored -> new ArrayList<>()).add(rule);
    }

    int settled = 0;
    BigDecimal total = MONEY_ZERO;
    List<SkippedReport> skipped = new ArrayList<>();
    for (Report report : candidates) {
      // 候选列表可能被另一请求同时读取。锁住报工，再用当前读检查是否已经结算。
      if (settlements.lockApprovedReport(report.id()) == null || settlements.countSettlements(report.id()) > 0) {
        continue;
      }
      List<SalaryRuleView> matches = rulesByOperation.getOrDefault(operationKey(report.operationCode()),
          rulesByOperation.getOrDefault(null, List.of()));
      if (matches.size() != 1) {
        String reason = matches.isEmpty() ? "无可用薪资规则" : "有多条匹配的启用薪资规则";
        skipped.add(new SkippedReport(report.id(), reason));
        continue;
      }
      SalaryRuleView rule = matches.getFirst();
      Amounts amounts = amounts(report, rule);
      settlements.insert(report, rule.id(), request.settlePeriod(), amounts);
      total = total.add(amounts.total());
      settled++;
    }
    return new BatchResult(request.settlePeriod(), settled, skipped.size(), List.copyOf(skipped), total);
  }

  public List<SalarySettlementView> details(Long workerId, String settlePeriod, SettlementStatus status,
      int limit, int offset) {
    if (settlePeriod != null) {
      period(settlePeriod);
    }
    return settlements.list(workerId, settlePeriod, status, limit, offset);
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public SearchResult listWithTotals(Long workerId, String settlePeriod, SettlementStatus status, int limit, int offset) {
    return new SearchResult(details(workerId, settlePeriod, status, limit, offset),
        settlements.totals(workerId, settlePeriod, status));
  }

  private static YearMonth period(String value) {
    if (!PERIOD.matcher(value).matches()) {
      throw new BusinessException(400, "VALIDATION_ERROR", "结算周期必须是有效的 YYYY-MM");
    }
    return YearMonth.parse(value);
  }

  private static String operationKey(String operation) {
    return operation.toUpperCase(Locale.ROOT);
  }

  private static Amounts amounts(Report report, SalaryRuleView rule) {
    BigDecimal piece = rule.payMode() == SalaryPayMode.TIME ? MONEY_ZERO
        : money(rule.piecePrice().multiply(BigDecimal.valueOf(report.qualifiedQty())));
    BigDecimal time = rule.payMode() == SalaryPayMode.PIECE ? MONEY_ZERO
        : money(rule.hourlyRate().multiply(report.actualWorkHours()));
    BigDecimal gross = piece.add(time);
    BigDecimal deduction = money(rule.defectDeductPrice().multiply(BigDecimal.valueOf(report.defectQty()))).min(gross);
    BigDecimal total = gross.subtract(deduction);
    if (piece.max(time).max(deduction).max(total).compareTo(MONEY_MAX) > 0) {
      throw BusinessException.conflict("报工单 " + report.id() + " 的结算金额超出数据库金额精度");
    }
    return new Amounts(piece, time, deduction, total);
  }

  private static BigDecimal money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP);
  }
}
