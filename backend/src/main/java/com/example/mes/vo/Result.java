package com.example.mes.vo;

import lombok.Data;

/**
 * 统一响应类
 * 接口返回的统一对象类，包含4个核心字段
 * @param <T> 泛型，代表返回的数据类型
 */
@Data // 使用 Lombok 自动生成 getter、setter、toString 等方法
public class Result<T> {

    /** 状态码（如 200 表示成功，404 表示不存在） */
    private Integer code;

    /** 请求是否成功 */
    private Boolean status;

    /** 响应消息（如 "操作成功"、"工单不存在"） */
    private String message;

    /** 响应数据，泛型对象 */
    private T data;

    /**
     * 无参构造方法
     */
    public Result() {
    }

    /**
     * 全参构造方法
     */
    public Result(Integer code, Boolean status, String message, T data) {
        this.code = code;
        this.status = status;
        this.message = message;
        this.data = data;
    }

    // ==================== 静态工厂方法 ====================

    /**
     * 成功响应（带数据）
     * @param data 需要返回的数据
     * @return 统一响应对象
     */
    public static <T> Result<T> success(T data) {
        return new Result<>(200, true, "操作成功", data);
    }

    /**
     * 成功响应（自定义消息）
     * @param message 自定义成功消息
     * @param data 需要返回的数据
     * @return 统一响应对象
     */
    public static <T> Result<T> success(String message, T data) {
        return new Result<>(200, true, message, data);
    }

    /**
     * 失败响应
     * @param code 错误码
     * @param message 错误消息
     * @return 统一响应对象
     */
    public static <T> Result<T> error(Integer code, String message) {
        return new Result<>(code, false, message, null);
    }
}