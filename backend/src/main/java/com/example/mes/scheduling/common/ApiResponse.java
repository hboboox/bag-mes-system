package com.example.mes.scheduling.common;

import java.time.OffsetDateTime;
import org.slf4j.MDC;

public record ApiResponse<T>(
    String code, String message, T data, String traceId, OffsetDateTime timestamp) {
  public static <T> ApiResponse<T> ok(T data) {
    return new ApiResponse<>(
        "OK",
        "success",
        data,
        MDC.get("traceId"),
        OffsetDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
  }

  public static ApiResponse<Object> error(String code, String message, Object data) {
    return new ApiResponse<>(
        code,
        message,
        data,
        MDC.get("traceId"),
        OffsetDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
  }
}
