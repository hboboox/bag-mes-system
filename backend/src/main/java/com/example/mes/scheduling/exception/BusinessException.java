package com.example.mes.scheduling.exception;

public class BusinessException extends RuntimeException {
  private final int status;
  private final String code;

  public BusinessException(int status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  public int getStatus() {
    return status;
  }

  public String getCode() {
    return code;
  }

  public static BusinessException notFound(String name) {
    return new BusinessException(404, "NOT_FOUND", name + "不存在");
  }

  public static BusinessException conflict(String message) {
    return new BusinessException(409, "BUSINESS_CONFLICT", message);
  }

  public static BusinessException invalid(String message) {
    return new BusinessException(400, "INVALID_INPUT", message);
  }
}
