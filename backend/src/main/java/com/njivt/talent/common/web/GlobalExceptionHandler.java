package com.njivt.talent.common.web;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理（T-005）：统一响应，不暴露堆栈。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常：按错误码映射真实 HTTP 状态码（P2 修订）。
     *
     * <p>修复前一律返回 HTTP 200 + body.code=E401/E403：前端只在 status===401 时刷新令牌，
     * 于是"控制器抛的 401 不触发续期、过滤器抛的 401 才触发"，两条路径行为不一致；
     * 监控与网关也无法按状态码统计失败率。</p>
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
        HttpStatus status = statusOf(ex.getErrorCode());
        log.warn("business exception: code={}, status={}, message={}",
                ex.getErrorCode().getCode(), status.value(), ex.getMessage());
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(ex.getErrorCode().getCode(), ex.getMessage(), TraceContext.get()));
    }

    /** 错误码 → HTTP 状态码：认证/授权/不存在/参数各自语义化，业务规则冲突用 422。 */
    static HttpStatus statusOf(ErrorCode code) {
        if (code == null) return HttpStatus.BAD_REQUEST;
        switch (code) {
            case UNAUTHORIZED:
                return HttpStatus.UNAUTHORIZED;
            case FORBIDDEN:
                return HttpStatus.FORBIDDEN;
            case NOT_FOUND:
                return HttpStatus.NOT_FOUND;
            case VALIDATION_ERROR:
                return HttpStatus.BAD_REQUEST;
            case QUALITY_GATE_BLOCKED:
            case DATA_SOURCE_ILLEGAL:
            case SOURCE_TRACE_MISSING:
                return HttpStatus.UNPROCESSABLE_ENTITY;
            case AI_GATEWAY_TIMEOUT:
                return HttpStatus.GATEWAY_TIMEOUT;
            default:
                return HttpStatus.INTERNAL_SERVER_ERROR;
        }
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleValidation(Exception ex) {
        log.warn("validation error: {}", ex.getMessage());
        return ApiResponse.fail(ErrorCode.VALIDATION_ERROR.getCode(),
                ErrorCode.VALIDATION_ERROR.getMessage(), TraceContext.get());
    }

    /** 请求参数缺失/类型错误：客户端问题，返回 E400，而不是 500 内部错误。 */
    @ExceptionHandler({
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class
    })
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleBadRequest(Exception ex) {
        log.warn("bad request: {}", ex.getMessage());
        return ApiResponse.fail(ErrorCode.VALIDATION_ERROR.getCode(),
                "请求参数缺失或格式不正确", TraceContext.get());
    }

    /**
     * 上传超过 Spring/容器限制：显式告知上限。
     * 业务层还有一道按 app.import.max-file-bytes 的校验，两层都做是为了"超限一定看得懂"。
     */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ApiResponse<Void> handleUploadTooLarge(Exception ex) {
        log.warn("upload too large: {}", ex.getMessage());
        return ApiResponse.fail(ErrorCode.VALIDATION_ERROR.getCode(),
                "文件超过上传上限（默认 20MB），请拆分后再上传", TraceContext.get());
    }

    /**
     * 其余 multipart 异常（典型：请求根本不是文件上传、缺少 file 域）。
     * 修复前与"超限"合并成 413，导致不带文件也被告知"文件超过上传上限"，语义错位。
     */
    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleMultipart(Exception ex) {
        log.warn("bad multipart request: {}", ex.getMessage());
        return ApiResponse.fail(ErrorCode.VALIDATION_ERROR.getCode(),
                "请以 multipart/form-data 提交，并携带 file 文件域", TraceContext.get());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnexpected(Exception ex) {
        log.error("unexpected error, traceId={}", TraceContext.get(), ex);
        return ApiResponse.fail(ErrorCode.INTERNAL_ERROR.getCode(),
                ErrorCode.INTERNAL_ERROR.getMessage(), TraceContext.get());
    }
}
