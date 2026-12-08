package com.example.mes.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/**
 * 严格 JSON 反序列化，复现实验二/三接口文档的约定：
 * “未知 JSON 字段及整数浮点截断、字符串数字转换均拒绝”。
 * <p>
 * 实验三原工程基于 Spring Boot 3 / Jackson 2，使用 {@code spring.jackson.mapper.allow-coercion-of-scalars=false}；
 * Jackson 3 已移除该 MapperFeature，改用 CoercionConfig 实现同等效果（见 ADR-008）。
 * 未知字段（FAIL_ON_UNKNOWN_PROPERTIES）与浮点转整数（ACCEPT_FLOAT_AS_INT）仍通过 application.properties 配置。
 */
@Configuration
public class JacksonConfig {

    @Bean
    JsonMapperBuilderCustomizer strictScalarCoercion() {
        return builder -> builder
                .withCoercionConfig(LogicalType.Integer, c -> c
                        .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .withCoercionConfig(LogicalType.Float, c -> c
                        .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .withCoercionConfig(LogicalType.Boolean, c -> c
                        .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail));
    }
}
