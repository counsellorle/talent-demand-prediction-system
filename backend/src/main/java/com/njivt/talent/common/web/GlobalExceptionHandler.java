package com.njivt.talent.common.web;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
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

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.OK)
    public ApiResponse<Void> handleBusiness(BusinessException ex) {
        log.warn("business exception: {}", ex.getMessage());
        return ApiResponse.fail(ex.getErrorCode().getCode(), ex.getMessage(), TraceContext.get());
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
     * 上传超过容器/Spring 限制：显式告知上限，而不是抛 500 "系统内部错误"。
     * 业务层还有一道按 app.import.max-file-bytes 的校验，两层都做是为了"超限一定看得懂"。
     */
    @ExceptionHandler({
            org.springframework.web.multipart.MaxUploadSizeExceededException.class,
            org.springframework.web.multipart.MultipartException.class
    })
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ApiResponse<Void> handleUploadTooLarge(Exception ex) {
        log.warn("upload rejected: {}", ex.getMessage());
        return ApiResponse.fail(ErrorCode.VALIDATION_ERROR.getCode(),
                "文件超过上传上限（默认 20MB），请拆分后再上传", TraceContext.get());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnexpected(Exception ex) {
        log.error("unexpected error, traceId={}", TraceContext.get(), ex);
        return ApiResponse.fail(ErrorCode.INTERNAL_ERROR.getCode(),
                ErrorCode.INTERNAL_ERROR.getMessage(), TraceContext.get());
    }
}
