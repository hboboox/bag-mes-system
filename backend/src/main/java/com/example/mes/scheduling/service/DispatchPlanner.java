package com.example.mes.scheduling.service;

import com.example.mes.scheduling.entity.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class DispatchPlanner {
  public enum Strategy { HYBRID_EDD_SPT, FIFO }

  public record ResourceWindow(Long equipmentId, Long workerId, String operationCode,
      String skillCode, BigDecimal speedFactor, LocalDateTime starts, LocalDateTime ends) {}

  public record Slot(Long equipmentId, Long workerId, LocalDateTime starts,
      LocalDateTime ends, String product) {}

  public record Input(List<WorkOrder> orders, List<Operation> operations,
      List<ResourceWindow> windows, List<Slot> booked, SchedulingStrategyParam params) {}

  private record Skill(String operation, String skill) {}
  private record Job(WorkOrder order, ArrayDeque<Operation> route, LocalDateTime ready) {}
  private record Choice(Slot slot, long load) {}

  public List<SchedulingResultDetail> plan(Input input, LocalDateTime start, Strategy strategy) {
    var windows = input.windows().stream().collect(Collectors.groupingBy(
        w -> new Skill(w.operationCode(), w.skillCode())));
    var routes = input.operations().stream().collect(Collectors.groupingBy(Operation::getWorkOrderId));
    Comparator<Job> order = Comparator.comparing(job -> job.order().getId());
    if (strategy == Strategy.HYBRID_EDD_SPT) {
      order = Comparator.comparingInt((Job job) -> -job.order().getPriority())
          .thenComparing(job -> job.order().getDueDate())
          .thenComparing(job -> job.route().getFirst().getStandardProcessingTime())
          .thenComparing(job -> job.order().getId());
    }
    var jobs = new PriorityQueue<>(order);
    for (var workOrder : input.orders()) {
      jobs.add(new Job(workOrder, new ArrayDeque<>(routes.get(workOrder.getId())), start));
    }
    var equipment = new Timeline();
    var people = new Timeline();
    input.booked().forEach(slot -> book(slot, equipment, people));
    List<SchedulingResultDetail> rows = new ArrayList<>();
    while (!jobs.isEmpty()) {
      Job job = jobs.remove();
      Operation op = job.route().removeFirst();
      var available = windows.getOrDefault(new Skill(op.getOperationCode(), op.getRequiredSkillCode()), List.of());
      var selected = choose(job, op, available, equipment, people, input.params());
      if (selected == null) {
        rows.add(detail(job, op, null, available.isEmpty()
            ? "NO_QUALIFIED_RESOURCE_WINDOW" : "NO_SLOT_BEFORE_DUE_DATE", strategy));
        for (Operation next : job.route()) {
          rows.add(detail(job, next, null, "PREDECESSOR_UNSCHEDULED", strategy));
        }
        continue;
      }
      Slot slot = selected.slot();
      book(slot, equipment, people);
      rows.add(detail(job, op, slot, null, strategy));
      if (!job.route().isEmpty()) jobs.add(new Job(job.order(), job.route(), slot.ends()));
    }
    return rows;
  }

  private Choice choose(Job job, Operation op, List<ResourceWindow> windows,
      Timeline equipment, Timeline people, SchedulingStrategyParam params) {
    Comparator<Choice> ranking = Comparator.comparing(c -> c.slot().ends());
    if (params.getBalanceLoad()) ranking = ranking.thenComparingLong(Choice::load);
    if (params.getMinimizeIdle()) ranking = ranking.thenComparing(c -> c.slot().starts());
    ranking = ranking.thenComparing(c -> c.slot().equipmentId()).thenComparing(c -> c.slot().workerId());
    Choice best = null;
    for (ResourceWindow window : windows) {
      long milliseconds = op.getStandardProcessingTime().multiply(BigDecimal.valueOf(60_000))
          .divide(window.speedFactor(), 0, RoundingMode.CEILING).longValueExact();
      LocalDateTime cursor = max(job.ready(), window.starts());
      LocalDateTime deadline = min(window.ends(), job.order().getDueDate());
      while (true) {
        LocalDateTime end = cursor.plus(milliseconds, java.time.temporal.ChronoUnit.MILLIS);
        if (end.isAfter(deadline)) break;
        var machineFree = equipment.next(window.equipmentId(), cursor, end,
            job.order().getProductName(), params.getSetupPenaltyMinutes());
        var workerFree = people.next(window.workerId(), cursor, end, job.order().getProductName(), 0);
        var next = max(machineFree, workerFree);
        if (!cursor.equals(next)) {
          cursor = next;
          continue;
        }
        var candidate = new Choice(new Slot(window.equipmentId(), window.workerId(), cursor, end,
            job.order().getProductName()), equipment.load.getOrDefault(window.equipmentId(), 0L));
        if (best == null || ranking.compare(candidate, best) < 0) best = candidate;
        break;
      }
    }
    return best;
  }

  private void book(Slot slot, Timeline equipment, Timeline people) {
    equipment.add(slot.equipmentId(), slot);
    people.add(slot.workerId(), slot);
  }

  private SchedulingResultDetail detail(Job job, Operation op, Slot slot, String reason, Strategy strategy) {
    var row = new SchedulingResultDetail();
    row.setWorkOrderId(job.order().getId());
    row.setOperationId(op.getId());
    row.setSchedulingStatus(slot != null ? "SCHEDULED" :
        ("PREDECESSOR_UNSCHEDULED".equals(reason) ? "UNASSIGNED" : "CONFLICT"));
    row.setConflictReason(reason);
    if (slot != null) {
      row.setEquipmentId(slot.equipmentId());
      row.setWorkerId(slot.workerId());
      row.setStartTime(slot.starts());
      row.setEndTime(slot.ends());
      row.setAllocationReason(strategy.name() + "; priority=" + job.order().getPriority()
          + "; due=" + job.order().getDueDate() + "; batchMinutes=" + op.getStandardProcessingTime()
          + "; earliest feasible finish; qualified staff and shift");
    }
    return row;
  }

  private static LocalDateTime min(LocalDateTime a, LocalDateTime b) { return a.isBefore(b) ? a : b; }
  private static LocalDateTime max(LocalDateTime a, LocalDateTime b) { return a.isAfter(b) ? a : b; }

  private static class Timeline {
    private final Map<Long, NavigableMap<LocalDateTime, Slot>> byResource = new HashMap<>();
    private final Map<Long, Long> load = new HashMap<>();

    void add(Long id, Slot slot) {
      byResource.computeIfAbsent(id, key -> new TreeMap<>()).put(slot.starts(), slot);
      load.merge(id, java.time.Duration.between(slot.starts(), slot.ends()).toMillis(), Long::sum);
    }

    LocalDateTime next(Long id, LocalDateTime start, LocalDateTime end, String product, int penalty) {
      var slots = byResource.get(id);
      if (slots == null) return start;
      var previous = slots.floorEntry(start);
      if (previous != null) {
        var slot = previous.getValue();
        var free = slot.ends().plusMinutes(gap(product, slot, penalty));
        if (free.isAfter(start)) return free;
      }
      var following = slots.higherEntry(start);
      if (following != null) {
        var slot = following.getValue();
        if (end.plusMinutes(gap(product, slot, penalty)).isAfter(slot.starts())) {
          return slot.ends().plusMinutes(gap(product, slot, penalty));
        }
      }
      return start;
    }

    private int gap(String product, Slot slot, int penalty) {
      return product.equals(slot.product()) ? 0 : penalty;
    }
  }
}
