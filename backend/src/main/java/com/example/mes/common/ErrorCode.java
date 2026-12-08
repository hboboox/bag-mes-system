package com.example.mes.common;

import lombok.Getter;

/**
 * 统一错误码。与 {@link com.example.mes.vo.Result#code} 对应，沿用 HTTP 语义便于前端判断。
 */
@Getter
public enum ErrorCode {

    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "请求参数错误"),
    NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),
    CONFLICT(409, "数据冲突"),
    PAYLOAD_TOO_LARGE(413, "上传文件过大"),
    UNPROCESSABLE(422, "数据校验未通过"),
    INTERNAL_ERROR(500, "系统内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
