package com.njivt.talent.common.log;

import org.slf4j.MDC;

/**
 * traceId 上下文（T-006）。基于 MDC，日志格式中通过 %X{traceId} 输出。
 */
public final class TraceContext {
    public static final String KEY = "traceId";

    private TraceContext() {}

    public static String get() {
        return MDC.get(KEY);
    }

    public static void set(String traceId) {
        MDC.put(KEY, traceId);
    }

    public static void clear() {
        MDC.remove(KEY);
    }
}
