package com.njivt.talent.audit;

import java.util.List;

/**
 * P1 / REQ-18 / AC-25：审计日志存储扩展点。
 *
 * <p>审计语义是「只写不改不删」，所以接口只有追加与全量读取两个动作，
 * 没有 update/delete——实现类也无法暴露删除能力（审计员只读由 RBAC 保证）。</p>
 */
public interface AuditStore {

    /** 追加一条审计日志（实现不得抛异常打断业务，失败须自行降级并留痕）。 */
    void append(AuditLog log);

    /** 全量读取（按时间顺序）；返回副本，调用方修改不影响存储。 */
    List<AuditLog> findAll();
}
