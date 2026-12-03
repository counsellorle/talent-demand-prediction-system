package com.njivt.talent.report.event;

/**
 * 报告事件发布器（T-045 / ADR-07 薄领域层）：函数式接口。
 * 默认装配为日志/内存实现，未来替换为 RocketMQ 发布器即可，编排代码不变。
 */
@FunctionalInterface
public interface ReportEventPublisher {
    void publish(ReportEvent event);
}
