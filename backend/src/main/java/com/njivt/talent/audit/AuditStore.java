package com.njivt.talent.audit;

import java.util.ArrayList;
import java.util.List;

/**
 * P1 / REQ-18 / AC-25：审计日志存储扩展点。
 *
 * <p>审计语义是「只写不改不删」，所以接口只有追加与读取，没有 update/delete——
 * 实现类也无法暴露删除能力（审计员只读由 RBAC 保证）。</p>
 *
 * <p>P2 修订：登录与业务操作都写这张表，全量读取会随运行时间线性变慢，故增加
 * 游标分页（按自增 id 倒序取最近 N 条）。"全量"由 CSV 导出承担，查询接口按页返回。</p>
 */
public interface AuditStore {

    /** 追加一条审计日志（实现不得抛异常打断业务，失败须自行降级并留痕）。 */
    void append(AuditLog log);

    /** 全量读取（按时间顺序）；返回副本，调用方修改不影响存储。 */
    List<AuditLog> findAll();

    /**
     * 游标分页：取 id 小于 {@code beforeId}（null 表示从最新开始）的最近 {@code limit} 条，
     * 按时间正序返回。默认实现基于 findAll，真实存储应下推到 SQL。
     */
    default List<AuditLog> findPage(Long beforeId, int limit) {
        List<AuditLog> all = findAll();
        List<AuditLog> filtered = new ArrayList<AuditLog>();
        for (AuditLog l : all) {
            if (beforeId == null || l.getId() < beforeId) {
                filtered.add(l);
            }
        }
        if (filtered.size() <= limit) {
            return filtered;
        }
        return new ArrayList<AuditLog>(filtered.subList(filtered.size() - limit, filtered.size()));
    }
}
