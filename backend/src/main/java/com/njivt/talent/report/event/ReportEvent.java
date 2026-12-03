package com.njivt.talent.report.event;

/**
 * 报告生成事件（T-045 ADR-07）：RocketMQ 薄适配点。
 * 当前默认实现为函数式发布器（内存/日志），不依赖 MQ 中间件即可验证业务；
 * 未来接入 RocketMQ 时只需替换发布器实现，领域编排不变。
 */
public class ReportEvent {
    private final Long reportId;
    private final String period;
    private final String status;

    public ReportEvent(Long reportId, String period, String status) {
        this.reportId = reportId;
        this.period = period;
        this.status = status;
    }

    public Long getReportId() { return reportId; }
    public String getPeriod() { return period; }
    public String getStatus() { return status; }

    /** 函数式发布器（测试与默认装配使用）。 */
    @FunctionalInterface
    public interface Publisher {
        void publish(ReportEvent event);
    }
}
