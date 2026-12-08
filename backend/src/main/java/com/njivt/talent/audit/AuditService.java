package com.njivt.talent.audit;

import com.njivt.talent.common.log.TraceContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * M6 / T-058 / AC-25 / REQ-18 / INV-07：审计日志服务。
 * - 记录操作/登录日志（写）；
 * - 全量查询只读（返回不可变副本）；
 * - 敏感字段（口令/令牌）脱敏后再记录；
 * - 导出审计报表（CSV）。
 *
 * <p>P1 修订：日志不再固定存内存，改由 {@link AuditStore} 落库（生产用 {@link JdbcAuditStore}，
 * 测试/联调默认 {@link InMemoryAuditStore}）。服务本身不感知存储实现。</p>
 *
 * <p>审计日志只写不删不改；审计员通过 RBAC 仅获只读权限（见 RbacPolicy）。</p>
 */
public class AuditService {

    private final AuditStore store;
    private final AtomicLong seq = new AtomicLong(0);

    /** 敏感字段匹配：password/pwd/token/secret 后的值（=或: 分隔）。 */
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(password|passwd|pwd|token|secret|access[_-]?key)\\s*[=:]\\s*[^\\s,;]+");

    /** 兼容既有调用：默认内存存储（测试 / 无库联调）。 */
    public AuditService() {
        this(new InMemoryAuditStore());
    }

    public AuditService(AuditStore store) {
        if (store == null) {
            throw new IllegalArgumentException("审计存储不能为空");
        }
        this.store = store;
    }

    /** 记录一条日志；敏感字段脱敏。 */
    public AuditLog record(String actor, String operation, String detail, String result) {
        String safeDetail = mask(detail);
        String traceId = TraceContext.get();
        if (traceId == null || traceId.trim().isEmpty()) {
            traceId = "audit-" + java.util.UUID.randomUUID().toString().replace("-", "");
        }
        AuditLog entry = new AuditLog(seq.incrementAndGet(), actor, operation, safeDetail,
                result, traceId, new Date());
        store.append(entry);
        return entry;
    }

    /** 全量日志（只读副本）。仅用于 CSV 导出与内部断言，页面查询走 {@link #queryPage}。 */
    public List<AuditLog> queryAll() {
        return Collections.unmodifiableList(new ArrayList<>(store.findAll()));
    }

    /** 默认页大小与上限：防止一次拉全表把审计页拖死。 */
    public static final int DEFAULT_PAGE_SIZE = 200;
    public static final int MAX_PAGE_SIZE = 1000;

    /**
     * 游标分页查询：{@code beforeId} 为上一页最后一条的 id（首页传 null）。
     * 返回按时间正序的最近 N 条；调用方可拿最后一条 id 作为下一页游标。
     */
    public List<AuditLog> queryPage(Long beforeId, Integer limit) {
        int size = limit == null ? DEFAULT_PAGE_SIZE : Math.max(1, Math.min(limit, MAX_PAGE_SIZE));
        return Collections.unmodifiableList(new ArrayList<>(store.findPage(beforeId, size)));
    }

    /** 按操作类型过滤。 */
    public List<AuditLog> queryByOperation(String operation) {
        List<AuditLog> result = new ArrayList<>();
        for (AuditLog l : store.findAll()) {
            if (l.getOperation() != null && l.getOperation().equalsIgnoreCase(operation)) {
                result.add(l);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 导出审计报表（CSV，含表头）。 */
    public String exportCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("id,actor,operation,detail,result,traceId,timestamp\n");
        for (AuditLog l : queryAll()) {
            sb.append(l.getId()).append(',')
                    .append(csv(l.getActor())).append(',')
                    .append(csv(l.getOperation())).append(',')
                    .append(csv(l.getDetail())).append(',')
                    .append(csv(l.getResult())).append(',')
                    .append(csv(l.getTraceId())).append(',')
                    .append(l.getTimestamp() == null ? "" : l.getTimestamp().getTime()).append('\n');
        }
        return sb.toString();
    }

    /** 脱敏：将敏感字段的值替换为 ***，保留字段名便于审计识别。 */
    static String mask(String detail) {
        if (detail == null || detail.isEmpty()) return detail;
        java.util.regex.Matcher m = SENSITIVE.matcher(detail);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String matched = m.group();
            int sep = matched.indexOf('=') >= 0 ? matched.indexOf('=') : matched.indexOf(':');
            String masked = matched.substring(0, sep + 1) + "***";
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(masked));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String csv(String s) {
        if (s == null) return "";
        String v = s.replace("\"", "\"\"");
        return "\"" + v + "\"";
    }
}
