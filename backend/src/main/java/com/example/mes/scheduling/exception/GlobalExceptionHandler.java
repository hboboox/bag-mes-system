package com.example.mes.scheduling.exception;

import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice(basePackages = {"com.example.mes.scheduling", "com.example.mes.closedloop"})
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BusinessException.class)
  ResponseEntity<ApiResponse<Object>> business(BusinessException e) {
    return ResponseEntity.status(e.getStatus())
        .body(ApiResponse.error(e.getCode(), e.getMessage(), null));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiResponse<Object>> validation(MethodArgumentNotValidException e) {
    List<String> errors =
        e.getBindingResult().getFieldErrors().stream()
            .map(x -> x.getField() + ": " + x.getDefaultMessage())
            .sorted()
            .toList();
    return ResponseEntity.badRequest()
        .body(ApiResponse.error("VALIDATION_ERROR", "参数校验失败", errors));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    HandlerMethodValidationException.class,
    ConstraintViolationException.class,
    ServletRequestBindingException.class
  })
  ResponseEntity<ApiResponse<Object>> malformed(Exception e) {
    return ResponseEntity.badRequest()
        .body(ApiResponse.error("INVALID_INPUT", "参数缺失、格式、类型或取值不合法", null));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiResponse<Object>> integrity(DataIntegrityViolationException e) {
    log.warn("Database integrity conflict: {} - {}", e.getClass().getSimpleName(),
        e.getMostSpecificCause().getMessage());
    return ResponseEntity.status(409)
        .body(ApiResponse.error("DATA_CONFLICT", "编号/请求重复，存在引用或违反数据约束", null));
  }

  @ExceptionHandler(TransientDataAccessException.class)
  ResponseEntity<ApiResponse<Object>> retry(TransientDataAccessException e) {
    log.warn("Transient database conflict: {}", e.getClass().getSimpleName());
    return ResponseEntity.status(409)
        .body(ApiResponse.error("RETRY_CONFLICT", "并发操作冲突，请使用原请求键查询后重试", null));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ApiResponse<Object>> missing(NoResourceFoundException e) {
    return ResponseEntity.status(404).body(ApiResponse.error("NOT_FOUND", "接口不存在", null));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ApiResponse<Object>> method(HttpRequestMethodNotSupportedException e) {
    return ResponseEntity.status(405)
        .body(ApiResponse.error("METHOD_NOT_ALLOWED", "请求方法不支持", null));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiResponse<Object>> unexpected(Exception e) {
    log.error("Unexpected request failure", e);
    return ResponseEntity.internalServerError()
        .body(ApiResponse.error("INTERNAL_ERROR", "服务内部错误，请根据traceId查看日志", null));
  }
}
