package com.njivt.talent.prediction.domain;

/**
 * 事件消费输出（T-028/AC-28/29）。
 */
public class ConsumeOutcome {
    public enum Status { SUCCESS, DUPLICATE_SKIPPED, FAILED, DEAD_LETTER }

    private final Status status;
    private final String errorContext;

    private ConsumeOutcome(Status status, String errorContext) {
        this.status = status;
        this.errorContext = errorContext;
    }
    public static ConsumeOutcome success() { return new ConsumeOutcome(Status.SUCCESS, null); }
    public static ConsumeOutcome duplicate() { return new ConsumeOutcome(Status.DUPLICATE_SKIPPED, null); }
    public static ConsumeOutcome failed(String ctx) { return new ConsumeOutcome(Status.FAILED, ctx); }
    public static ConsumeOutcome deadLetter(String ctx) { return new ConsumeOutcome(Status.DEAD_LETTER, ctx); }

    public Status getStatus() { return status; }
    public String getErrorContext() { return errorContext; }
    public boolean isPersisted() { return status == Status.SUCCESS; }
}
