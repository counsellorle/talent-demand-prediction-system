package com.njivt.talent.common.exception;

/**
 * 错误码枚举。禁止返回语义不明的 null 或空结果掩盖错误（治理：失败显式）。
 */
public enum ErrorCode {
    INTERNAL_ERROR("E500", "系统内部错误"),
    VALIDATION_ERROR("E400", "参数校验失败"),
    CONFIG_ERROR("E900", "配置错误"),
    AI_GATEWAY_TIMEOUT("E501", "大模型网关超时"),
    AI_OUTPUT_INVALID("E502", "大模型输出结构非法"),
    SOURCE_TRACE_MISSING("E410", "来源溯源信息缺失"),
    QUALITY_GATE_BLOCKED("E411", "质量问题未处理，禁止用于分析"),
    DATA_SOURCE_ILLEGAL("E412", "数据源非合法公开来源"),
    NOT_FOUND("E404", "资源不存在"),
    UNAUTHORIZED("E401", "未认证"),
    FORBIDDEN("E403", "无权访问");

    private final String code;
    private final String message;

    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() { return code; }
    public String getMessage() { return message; }
}
