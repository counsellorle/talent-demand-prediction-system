package com.njivt.talent.collection.adapter;

import com.njivt.talent.collection.domain.CollectedRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次抓取的结果（M7）：除记录本身外保留计数与告警，
 * 使"抓了 1000 行、入库 800、跳过 150、拒绝 50"这种事实可被页面和审计复述，
 * 而不是只返回一个成功标记（AC-04 不静默跳过）。
 */
public class FetchResult {

    private final List<CollectedRecord> records = new ArrayList<CollectedRecord>();
    private final List<String> warnings = new ArrayList<String>();
    private final List<String> rejectReasons = new ArrayList<String>();
    private int rawCount;
    private int rejectedCount;
    private String sourceRef;

    public void add(CollectedRecord record) {
        records.add(record);
    }

    public void reject() {
        rejectedCount++;
    }

    /** 记录拒绝原因（最多保留 20 条），用于把"为什么一条都没入库"讲清楚。 */
    public void reject(String reason) {
        rejectedCount++;
        if (rejectReasons.size() < 20 && reason != null && !reason.trim().isEmpty()) {
            rejectReasons.add(reason);
        }
    }

    public List<String> getRejectReasons() {
        return rejectReasons;
    }

    public void warn(String message) {
        if (warnings.size() < 20) {
            warnings.add(message);
        }
    }

    public List<CollectedRecord> getRecords() { return records; }
    public List<String> getWarnings() { return warnings; }
    public int getRawCount() { return rawCount; }
    public void setRawCount(int rawCount) { this.rawCount = rawCount; }
    public int getRejectedCount() { return rejectedCount; }
    public void setRejectedCount(int rejectedCount) { this.rejectedCount = rejectedCount; }
    public String getSourceRef() { return sourceRef; }
    public void setSourceRef(String sourceRef) { this.sourceRef = sourceRef; }
}
