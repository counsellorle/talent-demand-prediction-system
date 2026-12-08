package com.njivt.talent.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * P1：内存审计存储（测试 / 无库联调）。
 *
 * <p>生命周期与进程一致，重启即清空——生产必须用 {@link JdbcAuditStore}，
 * 否则 AC-25「留痕可追溯」不成立。</p>
 */
public class InMemoryAuditStore implements AuditStore {

    private final List<AuditLog> logs = Collections.synchronizedList(new ArrayList<AuditLog>());

    @Override
    public void append(AuditLog log) {
        logs.add(log);
    }

    @Override
    public List<AuditLog> findAll() {
        synchronized (logs) {
            return new ArrayList<>(logs);
        }
    }
}
