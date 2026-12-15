package com.example.mes.aspect;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import com.example.mes.common.BusinessException;
import com.example.mes.common.ErrorCode;
import com.example.mes.entity.OperationLog;
import com.example.mes.service.OperationLogService;
import com.example.mes.vo.Result;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 接口耗时监控 + 操作日志审计切面。
 * <p>
 * 拦截所有 @RestController 方法，记录：接口路径、HTTP 方法、处理方法、请求参数、耗时、结果状态（Result.code/status 或异常）。
 * 日志同时输出到名为 {@code AUDIT} 的 logger 与 mes_operation_log 表（系统监控模块展示）。
 * 超过 {@code mes.audit.slow-threshold-ms} 的请求按 WARN 级别输出，便于定位性能瓶颈。
 */
@Aspect
@Component
@RequiredArgsConstructor
public class ApiLogAspect {

    private static final org.slf4j.Logger AUDIT = org.slf4j.LoggerFactory.getLogger("AUDIT");
    private static final int MAX_ARGS_LENGTH = 2000;

    private final OperationLogService operationLogService;

    @Value("${mes.audit.slow-threshold-ms:1000}")
    private long slowThresholdMs;

    @Value("${mes.audit.persist:true}")
    private boolean persist;

    @Around("within(@org.springframework.web.bind.annotation.RestController *)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.nanoTime();
        HttpServletRequest request = currentRequest();
        MethodSignature sig = (MethodSignature) pjp.getSignature();

        OperationLog entry = new OperationLog();
        entry.setHttpMethod(request == null ? "-" : request.getMethod());
        entry.setRequestUri(request == null ? "-" : request.getRequestURI());
        entry.setHandler(sig.getDeclaringType().getSimpleName() + "#" + sig.getName());
        entry.setRequestArgs(truncate(describeArgs(sig.getParameterNames(), pjp.getArgs())));
        entry.setClientIp(request == null ? null : clientIp(request));
        entry.setTraceId(org.slf4j.MDC.get("traceId"));

        try {
            Object ret = pjp.proceed();
            if (ret instanceof Result<?> r) {
                entry.setSuccess(Boolean.TRUE.equals(r.getStatus()));
                entry.setResultCode(r.getCode());
                if (!entry.getSuccess()) {
                    entry.setErrorMsg(truncate(r.getMessage(), 500));
                }
            } else if (ret instanceof com.example.mes.scheduling.common.ApiResponse<?> a) {
                // 排产与业务闭环接口：ApiResponse 成功时 code="OK"
                entry.setSuccess("OK".equals(a.code()));
                entry.setResultCode(ErrorCode.SUCCESS.getCode());
            } else {
                entry.setSuccess(true);
                entry.setResultCode(ErrorCode.SUCCESS.getCode());
            }
            return ret;
        } catch (Throwable t) {
            entry.setSuccess(false);
            if (t instanceof BusinessException be) {
                entry.setResultCode(be.getCode());
            } else if (t instanceof com.example.mes.scheduling.exception.BusinessException sbe) {
                // 实验三业务异常：记录其 HTTP 状态码（400/404/409）与业务码
                entry.setResultCode(sbe.getStatus());
            } else {
                entry.setResultCode(ErrorCode.INTERNAL_ERROR.getCode());
            }
            entry.setErrorMsg(truncate(t.getClass().getSimpleName() + ": " + t.getMessage(), 500));
            throw t;
        } finally {
            entry.setCostMs((System.nanoTime() - start) / 1_000_000);
            record(entry);
        }
    }

    private void record(OperationLog e) {
        String line = String.format("%s %s -> %s | code=%s ok=%s | %dms | args=%s",
                e.getHttpMethod(), e.getRequestUri(), e.getHandler(), e.getResultCode(), e.getSuccess(), e.getCostMs(),
                e.getRequestArgs());
        if (!e.getSuccess() || e.getCostMs() >= slowThresholdMs) {
            AUDIT.warn(line);
        } else {
            AUDIT.info(line);
        }
        // 查询日志本身不再落库，避免监控页刷新产生自我放大的噪音
        if (persist && !e.getRequestUri().startsWith("/api/v1/monitor")) {
            operationLogService.save(e);
        }
    }

    private String describeArgs(String[] names, Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        return java.util.stream.IntStream.range(0, args.length)
                .filter(i -> !(args[i] instanceof ServletRequest || args[i] instanceof ServletResponse
                        || args[i] instanceof BindingResult))
                .mapToObj(i -> (names != null && i < names.length ? names[i] : "arg" + i) + "=" + describe(args[i]))
                .collect(Collectors.joining(", "));
    }

    private String describe(Object arg) {
        if (arg instanceof MultipartFile f) {
            return "File(" + f.getOriginalFilename() + ", " + f.getSize() + "B)";
        }
        if (arg != null && arg.getClass().isArray()) {
            return arg instanceof Object[] arr ? Arrays.toString(arr) : arg.getClass().getSimpleName();
        }
        return String.valueOf(arg);
    }

    private HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                ? attrs.getRequest() : null;
    }

    private String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String s) {
        return truncate(s, MAX_ARGS_LENGTH);
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        String suffix = "...(truncated)";
        return s.length() <= max ? s : s.substring(0, max - suffix.length()) + suffix;
    }
}
