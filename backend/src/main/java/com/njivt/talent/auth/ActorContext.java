package com.njivt.talent.auth;

/**
 * 当前请求的操作人（线程内）：
 * 供"不是控制器直接处理、但需要记录操作人"的场景使用（如大模型网关写用量台账）。
 * 由 JwtAuthFilter 在解析令牌后写入、请求结束时清理，避免线程复用导致串号。
 */
public final class ActorContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<String>();

    private ActorContext() {
    }

    public static void set(String actor) {
        CURRENT.set(actor);
    }

    public static String get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
