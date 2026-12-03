package com.njivt.talent.audit;

import java.util.Date;

/**
 * M6 / T-058 / REQ-18：审计日志条目（不可变，只读）。
 */
public class AuditLog {
    private final Long id;
    private final String actor;
    private final String operation;
    private final String detail;
    private final String result;
    private final String traceId;
    private final Date timestamp;

    public AuditLog(Long id, String actor, String operation, String detail,
                    String result, String traceId, Date timestamp) {
        this.id = id;
        this.actor = actor;
        this.operation = operation;
        this.detail = detail;
        this.result = result;
        this.traceId = traceId;
        this.timestamp = timestamp;
    }

    public Long getId() { return id; }
    public String getActor() { return actor; }
    public String getOperation() { return operation; }
    public String getDetail() { return detail; }
    public String getResult() { return result; }
    public String getTraceId() { return traceId; }
    public Date getTimestamp() { return timestamp; }
}
