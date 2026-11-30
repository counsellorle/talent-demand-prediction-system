package com.njivt.talent.collection.service;

/**
 * 采集执行结果（T-015/ADR-07）。失败须保留上下文，禁止静默丢失。
 */
public class CollectionOutcome {
    public enum Status { SUCCESS, DUPLICATE_SKIPPED, FAILED, DEAD_LETTER }

    private final Status status;
    private final boolean persisted;
    private final String errorContext;

    private CollectionOutcome(Status status, boolean persisted, String errorContext) {
        this.status = status;
        this.persisted = persisted;
        this.errorContext = errorContext;
    }

    public static CollectionOutcome success() { return new CollectionOutcome(Status.SUCCESS, true, null); }
    public static CollectionOutcome duplicate() { return new CollectionOutcome(Status.DUPLICATE_SKIPPED, false, null); }
    public static CollectionOutcome failed(String context) { return new CollectionOutcome(Status.FAILED, false, context); }
    public static CollectionOutcome deadLetter(String context) { return new CollectionOutcome(Status.DEAD_LETTER, false, context); }

    public Status getStatus() { return status; }
    public boolean isPersisted() { return persisted; }
    public String getErrorContext() { return errorContext; }
}
