package com.example.mes.closedloop.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * 派工单状态及合法流转，与 03_schema_closed_loop.sql 中 ck_dispatch_status 一致。
 *
 * <pre>
 * PENDING ──► DISPATCHED ──► IN_PROGRESS ──► COMPLETED
 *    │            │               │
 *    └────────────┴───────────────┴──► CANCELLED
 * </pre>
 */
public enum DispatchStatus {
  PENDING,
  DISPATCHED,
  IN_PROGRESS,
  COMPLETED,
  CANCELLED;

  public Set<DispatchStatus> next() {
    return switch (this) {
      case PENDING -> EnumSet.of(DISPATCHED, CANCELLED);
      case DISPATCHED -> EnumSet.of(IN_PROGRESS, CANCELLED);
      case IN_PROGRESS -> EnumSet.of(COMPLETED, CANCELLED);
      case COMPLETED, CANCELLED -> EnumSet.noneOf(DispatchStatus.class);
    };
  }

  public boolean canMoveTo(DispatchStatus target) {
    return next().contains(target);
  }
}
