package com.njivt.talent.common.response;

/**
 * 统一响应结构 {code, message, data, traceId}（T-005）。
 */
public class ApiResponse<T> {
    private final String code;
    private final String message;
    private final T data;
    private final String traceId;

    private ApiResponse(String code, String message, T data, String traceId) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.traceId = traceId;
    }

    public static <T> ApiResponse<T> ok(T data, String traceId) {
        return new ApiResponse<>("0", "ok", data, traceId);
    }

    public static <T> ApiResponse<T> fail(String code, String message, String traceId) {
        return new ApiResponse<>(code, message, null, traceId);
    }

    public String getCode() { return code; }
    public String getMessage() { return message; }
    public T getData() { return data; }
    public String getTraceId() { return traceId; }
}
