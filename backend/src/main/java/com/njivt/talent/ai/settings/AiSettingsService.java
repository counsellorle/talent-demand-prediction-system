package com.njivt.talent.ai.settings;

import com.njivt.talent.common.config.AppProperties;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 大模型配置与用量（M9）。
 *
 * <p>做三件事：</p>
 * <ol>
 *   <li>供应商配置的增删改查与默认供应商切换（JDBC 落库；无库时落内存并回退环境变量）；</li>
 *   <li>解析"当前生效配置"给网关用（页面优先，环境变量兜底，都没有则显式失败）；</li>
 *   <li>记录每次调用的 token 用量并做汇总（今日/区间、按模型、按场景、按日趋势、最近调用）。</li>
 * </ol>
 *
 * <p>用量全部来自网关响应里的 usage 字段；网关没返回就记 0 并标记为"未返回"，
 * 不用字符数估算冒充真实用量。</p>
 */
public class AiSettingsService {

    private final JdbcTemplate jdbc;
    private final AppProperties props;

    /** 内存模式下的供应商与用量（进程内有效，重启回环境变量基线）。 */
    private final List<AiProvider> memoryProviders = Collections.synchronizedList(new ArrayList<AiProvider>());
    private final List<UsageRow> memoryUsage = Collections.synchronizedList(new ArrayList<UsageRow>());
    private long memoryProviderSeq = 0;
    private boolean seeded;

    public AiSettingsService(JdbcTemplate jdbc, AppProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    // ------------------------------------------------------------------ 供应商

    /** 供应商列表（密钥已脱敏，可直接下发前端）。 */
    public List<AiProvider> listMasked() {
        List<AiProvider> out = new ArrayList<AiProvider>();
        for (AiProvider p : listRaw()) {
            out.add(masked(p));
        }
        return out;
    }

    /** 带原始密钥的列表（仅内部使用：解析生效配置、连通性测试）。 */
    public List<AiProvider> listRaw() {
        ensureSeeded();
        if (jdbc == null) {
            synchronized (memoryProviders) {
                return new ArrayList<AiProvider>(memoryProviders);
            }
        }
        return jdbc.query("SELECT * FROM ai_provider ORDER BY is_default DESC, id", PROVIDER);
    }

    public AiProvider create(AiProvider in) {
        ensureSeeded();
        validate(in, true);
        if (existsName(in.getName(), null)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "配置名称已存在: " + in.getName());
        }
        boolean first = listRaw().isEmpty();
        if (jdbc == null) {
            synchronized (memoryProviders) {
                in.setId(++memoryProviderSeq);
                in.setDefault(first || in.isDefault());
                if (in.isDefault()) clearDefaultMemory(null);
                in.setUpdatedAt(new Date());
                memoryProviders.add(in);
            }
            return masked(in);
        }
        KeyHolder keys = new GeneratedKeyHolder();
        Boolean isDefault = first || in.isDefault();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO ai_provider (name, provider, base_url, api_key, chat_model, embed_model,"
                            + " auth_header, auth_prefix, temperature, max_tokens, timeout_ms, max_retries,"
                            + " is_default, enabled, remark) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            int i = 1;
            ps.setString(i++, in.getName());
            ps.setString(i++, in.getProvider());
            ps.setString(i++, in.getBaseUrl());
            ps.setString(i++, in.getApiKey());
            ps.setString(i++, in.getChatModel());
            ps.setString(i++, in.getEmbedModel());
            ps.setString(i++, in.getAuthHeader());
            ps.setString(i++, in.getAuthPrefix());
            ps.setDouble(i++, in.getTemperature());
            ps.setInt(i++, in.getMaxTokens());
            ps.setInt(i++, in.getTimeoutMs());
            ps.setInt(i++, in.getMaxRetries());
            ps.setBoolean(i++, isDefault);
            ps.setBoolean(i++, in.isEnabled());
            ps.setString(i, in.getRemark());
            return ps;
        }, keys);
        Number id = keys.getKey();
        Long newId = id == null ? null : id.longValue();
        if (isDefault) setDefault(newId);
        return masked(requireRaw(newId));
    }

    public AiProvider update(Long id, AiProvider in) {
        AiProvider current = requireRaw(id);
        if (in.getName() != null && !in.getName().equals(current.getName()) && existsName(in.getName(), id)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "配置名称已存在: " + in.getName());
        }
        merge(current, in);
        validate(current, false);
        if (jdbc == null) {
            synchronized (memoryProviders) {
                current.setUpdatedAt(new Date());
            }
            return masked(current);
        }
        jdbc.update("UPDATE ai_provider SET name=?, base_url=?, api_key=?, chat_model=?, embed_model=?,"
                        + " auth_header=?, auth_prefix=?, temperature=?, max_tokens=?, timeout_ms=?,"
                        + " max_retries=?, enabled=?, remark=? WHERE id=?",
                current.getName(), current.getBaseUrl(), current.getApiKey(), current.getChatModel(),
                current.getEmbedModel(), current.getAuthHeader(), current.getAuthPrefix(),
                current.getTemperature(), current.getMaxTokens(), current.getTimeoutMs(),
                current.getMaxRetries(), current.isEnabled(), current.getRemark(), id);
        return masked(requireRaw(id));
    }

    public void delete(Long id) {
        AiProvider current = requireRaw(id);
        if (jdbc == null) {
            memoryProviders.remove(current);
            ensureOneDefaultMemory();
            return;
        }
        jdbc.update("DELETE FROM ai_provider WHERE id = ?", id);
        ensureOneDefaultJdbc();
    }

    public AiProvider setDefault(Long id) {
        AiProvider target = requireRaw(id);
        if (!target.isEnabled()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "配置已停用，不能设为当前生效配置");
        }
        if (jdbc == null) {
            synchronized (memoryProviders) {
                clearDefaultMemory(id);
                target.setDefault(true);
            }
            return masked(target);
        }
        jdbc.update("UPDATE ai_provider SET is_default = (id = ?)", id);
        return masked(requireRaw(id));
    }

    /** 当前生效配置：库里的默认供应商优先，其次环境变量。 */
    public AiRuntimeConfig effective() {
        for (AiProvider p : listRaw()) {
            if (p.isDefault() && p.isEnabled() && p.getApiKey() != null && !p.getApiKey().trim().isEmpty()) {
                return p.toRuntimeConfig();
            }
        }
        AppProperties.AiService env = props.getAiService();
        return new AiRuntimeConfig("环境变量", env.getLlmGatewayUrl(), env.getApiKey(),
                env.getChatModel(), env.getEmbedModel(), env.getAuthHeader(), env.getAuthPrefix(),
                0.3, 800, env.getTimeoutMs(), env.getMaxRetries());
    }

    /** 生效配置的来源说明（页面展示"当前用的是哪套配置"）。 */
    public Map<String, Object> effectiveInfo() {
        AiRuntimeConfig cfg = effective();
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("name", cfg.getName());
        out.put("model", cfg.getChatModel());
        out.put("baseUrl", cfg.getBaseUrl());
        out.put("usable", cfg.usable());
        out.put("keyMasked", AiProvider.maskKey(cfg.getApiKey()));
        out.put("fromDatabase", !"环境变量".equals(cfg.getName()));
        return out;
    }

    public AiProvider requireRaw(Long id) {
        for (AiProvider p : listRaw()) {
            if (p.getId() != null && p.getId().equals(id)) return p;
        }
        throw new BusinessException(ErrorCode.NOT_FOUND, "大模型配置不存在: " + id);
    }

    public AiProvider get(Long id) {
        return masked(requireRaw(id));
    }

    /**
     * 某条配置的运行时配置（连通性测试用）。
     *
     * <p>库里不保存环境变量派生的密钥（避免明文副本落到数据库与备份里），因此当记录密钥为空
     * 且网关地址与环境变量一致时，运行期临时回退到 {@code AI_LLM_API_KEY}。该回退只存在于
     * 内存中的运行时对象，不写回数据库，也不出现在任何接口返回里。</p>
     */
    public AiRuntimeConfig runtimeConfigFor(Long id) {
        AiRuntimeConfig base = requireRaw(id).toRuntimeConfig();
        String key = base.getApiKey();
        if (key == null || key.trim().isEmpty()) {
            AppProperties.AiService env = props.getAiService();
            if (env.getLlmGatewayUrl() != null && env.getLlmGatewayUrl().equals(base.getBaseUrl())) {
                key = env.getApiKey();
            }
        }
        return new AiRuntimeConfig(base.getName(), base.getBaseUrl(), key, base.getChatModel(),
                base.getEmbedModel(), base.getAuthHeader(), base.getAuthPrefix(), base.getTemperature(),
                base.getMaxTokens(), base.getTimeoutMs(), base.getMaxRetries());
    }

    // ------------------------------------------------------------------ 用量

    /** 记录一次调用（网关返回什么就记什么）。 */
    public void recordUsage(String providerName, String model, String scene, long promptTokens,
                            long completionTokens, long totalTokens, long latencyMs,
                            boolean success, String errorCode, String operator) {
        UsageRow row = new UsageRow(providerName, model, truncate(scene, 32), promptTokens, completionTokens,
                totalTokens, latencyMs, success, errorCode, operator, new Date());
        if (jdbc == null) {
            memoryUsage.add(row);
            return;
        }
        try {
            jdbc.update("INSERT INTO ai_usage (provider_name, model, scene, prompt_tokens, completion_tokens,"
                            + " total_tokens, latency_ms, success, error_code, operator)"
                            + " VALUES (?,?,?,?,?,?,?,?,?,?)",
                    row.providerName, row.model, row.scene, row.promptTokens, row.completionTokens,
                    row.totalTokens, row.latencyMs, row.success, row.errorCode, row.operator);
        } catch (RuntimeException e) {
            // 用量台账写失败不应让业务调用失败（但要在日志里留痕）
            System.err.println("[ai-usage] 记录失败: " + e.getMessage());
        }
    }

    /** 用量汇总：区间 totals + 按模型/场景 + 日趋势 + 最近调用。 */
    public Map<String, Object> usage(int days) {
        int window = Math.max(1, Math.min(days, 180));
        long totalCalls;
        long successCalls;
        long promptTokens;
        long completionTokens;
        long totalTokens;
        long avgLatency;
        List<Map<String, Object>> byModel;
        List<Map<String, Object>> byScene;
        List<Map<String, Object>> trend;
        List<Map<String, Object>> recent;
        long todayTokens;
        long todayCalls;

        if (jdbc == null) {
            List<UsageRow> rows = new ArrayList<UsageRow>(memoryUsage);
            Date since = shiftDays(window);
            Date todayStart = startOfToday();
            List<UsageRow> inWindow = new ArrayList<UsageRow>();
            for (UsageRow r : rows) if (r.createdAt.after(since)) inWindow.add(r);
            totalCalls = inWindow.size();
            successCalls = inWindow.stream().filter(r -> r.success).count();
            promptTokens = inWindow.stream().mapToLong(r -> r.promptTokens).sum();
            completionTokens = inWindow.stream().mapToLong(r -> r.completionTokens).sum();
            totalTokens = inWindow.stream().mapToLong(r -> r.totalTokens).sum();
            avgLatency = totalCalls == 0 ? 0 : (long) inWindow.stream().mapToLong(r -> r.latencyMs).average().orElse(0);
            byModel = groupMemory(inWindow, true);
            byScene = groupMemory(inWindow, false);
            trend = trendMemory(inWindow, window);
            recent = recentMemory(rows, 20);
            todayTokens = rows.stream().filter(r -> r.createdAt.after(todayStart)).mapToLong(r -> r.totalTokens).sum();
            todayCalls = rows.stream().filter(r -> r.createdAt.after(todayStart)).count();
        } else {
            Date since = shiftDays(window);
            Map<String, Object> totals = jdbc.queryForMap(
                    "SELECT COUNT(*) calls, SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END) ok,"
                            + " COALESCE(SUM(prompt_tokens),0) pt, COALESCE(SUM(completion_tokens),0) ct,"
                            + " COALESCE(SUM(total_tokens),0) tt, COALESCE(AVG(latency_ms),0) lat"
                            + " FROM ai_usage WHERE created_at >= ?", new Timestamp(since.getTime()));
            totalCalls = num(totals.get("calls"));
            successCalls = num(totals.get("ok"));
            promptTokens = num(totals.get("pt"));
            completionTokens = num(totals.get("ct"));
            totalTokens = num(totals.get("tt"));
            avgLatency = num(totals.get("lat"));
            byModel = jdbc.query("SELECT COALESCE(model,'未知') name, COUNT(*) calls,"
                            + " COALESCE(SUM(total_tokens),0) tokens FROM ai_usage WHERE created_at >= ?"
                            + " GROUP BY 1 ORDER BY tokens DESC LIMIT 10",
                    (rs, i) -> row(rs.getString("name"), rs.getLong("calls"), rs.getLong("tokens")),
                    new Timestamp(since.getTime()));
            byScene = jdbc.query("SELECT COALESCE(scene,'OTHER') name, COUNT(*) calls,"
                            + " COALESCE(SUM(total_tokens),0) tokens FROM ai_usage WHERE created_at >= ?"
                            + " GROUP BY 1 ORDER BY tokens DESC LIMIT 10",
                    (rs, i) -> row(rs.getString("name"), rs.getLong("calls"), rs.getLong("tokens")),
                    new Timestamp(since.getTime()));
            trend = jdbc.query("SELECT DATE_FORMAT(created_at, '%Y-%m-%d') d, COUNT(*) calls,"
                            + " COALESCE(SUM(total_tokens),0) tokens FROM ai_usage WHERE created_at >= ?"
                            + " GROUP BY 1 ORDER BY 1",
                    (rs, i) -> {
                        Map<String, Object> m = new LinkedHashMap<String, Object>();
                        m.put("date", rs.getString("d"));
                        m.put("calls", rs.getLong("calls"));
                        m.put("tokens", rs.getLong("tokens"));
                        return m;
                    }, new Timestamp(since.getTime()));
            recent = jdbc.query("SELECT * FROM ai_usage ORDER BY id DESC LIMIT 20", (rs, i) -> {
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                m.put("id", rs.getLong("id"));
                m.put("providerName", rs.getString("provider_name"));
                m.put("model", rs.getString("model"));
                m.put("scene", rs.getString("scene"));
                m.put("promptTokens", rs.getInt("prompt_tokens"));
                m.put("completionTokens", rs.getInt("completion_tokens"));
                m.put("totalTokens", rs.getInt("total_tokens"));
                m.put("latencyMs", rs.getInt("latency_ms"));
                m.put("success", rs.getBoolean("success"));
                m.put("errorCode", rs.getString("error_code"));
                m.put("operator", rs.getString("operator"));
                Timestamp ts = rs.getTimestamp("created_at");
                m.put("createdAt", ts == null ? null : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(ts));
                return m;
            });
            Map<String, Object> today = jdbc.queryForMap(
                    "SELECT COUNT(*) calls, COALESCE(SUM(total_tokens),0) tt FROM ai_usage"
                            + " WHERE created_at >= ?", new Timestamp(startOfToday().getTime()));
            todayCalls = num(today.get("calls"));
            todayTokens = num(today.get("tt"));
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("days", window);
        out.put("calls", totalCalls);
        out.put("successCalls", successCalls);
        out.put("successRate", totalCalls == 0 ? null : Math.round(successCalls * 1000.0 / totalCalls) / 10.0);
        out.put("promptTokens", promptTokens);
        out.put("completionTokens", completionTokens);
        out.put("totalTokens", totalTokens);
        out.put("avgLatencyMs", avgLatency);
        out.put("todayCalls", todayCalls);
        out.put("todayTokens", todayTokens);
        out.put("byModel", byModel);
        out.put("byScene", byScene);
        out.put("trend", trend);
        out.put("recent", recent);
        return out;
    }

    // ------------------------------------------------------------------ 内部

    private void ensureSeeded() {
        if (seeded) return;
        synchronized (this) {
            if (seeded) return;
            if (jdbc == null) {
                if (memoryProviders.isEmpty()) {
                    AppProperties.AiService env = props.getAiService();
                    AiProvider p = new AiProvider();
                    p.setId(++memoryProviderSeq);
                    p.setName("环境变量");
                    p.setBaseUrl(env.getLlmGatewayUrl());
                    p.setApiKey(env.getApiKey());
                    p.setChatModel(env.getChatModel());
                    p.setEmbedModel(env.getEmbedModel());
                    p.setAuthHeader(env.getAuthHeader());
                    p.setAuthPrefix(env.getAuthPrefix());
                    p.setTimeoutMs(env.getTimeoutMs());
                    p.setMaxRetries(env.getMaxRetries());
                    p.setDefault(true);
                    p.setEnabled(true);
                    p.setRemark("由 AI_LLM_* 环境变量导入，可在页面改为自定义配置");
                    memoryProviders.add(p);
                }
            } else {
                Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM ai_provider", Integer.class);
                if (count != null && count == 0) {
                    AppProperties.AiService env = props.getAiService();
                    try {
                        // 密钥不落库：种子记录只保存网关/模型等非敏感字段，密钥在运行期取自
                        // AI_LLM_API_KEY（见 runtimeConfigFor / effective），避免明文副本进入
                        // 数据库与备份。页面上配置的自定义供应商仍按其填写的密钥存库。
                        jdbc.update("INSERT INTO ai_provider (name, provider, base_url, api_key, chat_model,"
                                        + " embed_model, auth_header, auth_prefix, timeout_ms, max_retries,"
                                        + " is_default, enabled, remark)"
                                        + " VALUES ('环境变量','OPENAI_COMPAT',?,'',?,?,?,?,?,?,1,1,?)",
                                env.getLlmGatewayUrl(), env.getChatModel(),
                                env.getEmbedModel(), env.getAuthHeader(), env.getAuthPrefix(),
                                env.getTimeoutMs(), env.getMaxRetries(),
                                "由 AI_LLM_* 环境变量导入；密钥不落库，运行期取环境变量，可在页面改为自定义配置");
                    } catch (RuntimeException ignore) {
                        // 并发首次写入重复键，忽略
                    }
                }
            }
            seeded = true;
        }
    }

    private void validate(AiProvider p, boolean requireKey) {
        if (p.getName() == null || p.getName().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "配置名称不能为空");
        }
        if (p.getBaseUrl() == null || !p.getBaseUrl().trim().matches("^https?://.+")) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "网关地址必须以 http:// 或 https:// 开头");
        }
        if (requireKey && (p.getApiKey() == null || p.getApiKey().trim().isEmpty())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "密钥不能为空");
        }
        if (p.getChatModel() == null || p.getChatModel().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "对话模型不能为空");
        }
        if (p.getTemperature() < 0 || p.getTemperature() > 2) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "temperature 需在 0~2 之间");
        }
        if (p.getMaxTokens() <= 0 || p.getMaxTokens() > 32000) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "max_tokens 需在 1~32000 之间");
        }
        if (p.getTimeoutMs() < 1000 || p.getTimeoutMs() > 120000) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "超时需在 1000~120000 毫秒之间");
        }
        if (p.getAuthHeader() == null || p.getAuthHeader().trim().isEmpty()) p.setAuthHeader("Authorization");
        if (p.getAuthPrefix() == null) p.setAuthPrefix("");
    }

    private void merge(AiProvider target, AiProvider in) {
        if (in.getName() != null && !in.getName().trim().isEmpty()) target.setName(in.getName().trim());
        if (in.getBaseUrl() != null && !in.getBaseUrl().trim().isEmpty()) target.setBaseUrl(in.getBaseUrl().trim());
        if (in.getApiKey() != null && !in.getApiKey().trim().isEmpty()) target.setApiKey(in.getApiKey().trim());
        if (in.getChatModel() != null && !in.getChatModel().trim().isEmpty()) target.setChatModel(in.getChatModel().trim());
        target.setEmbedModel(in.getEmbedModel());
        if (in.getAuthHeader() != null) target.setAuthHeader(in.getAuthHeader());
        if (in.getAuthPrefix() != null) target.setAuthPrefix(in.getAuthPrefix());
        if (in.getTemperature() > 0) target.setTemperature(in.getTemperature());
        if (in.getMaxTokens() > 0) target.setMaxTokens(in.getMaxTokens());
        if (in.getTimeoutMs() > 0) target.setTimeoutMs(in.getTimeoutMs());
        if (in.getMaxRetries() >= 0) target.setMaxRetries(in.getMaxRetries());
        target.setEnabled(in.isEnabled());
        if (in.getRemark() != null) target.setRemark(in.getRemark());
    }

    private boolean existsName(String name, Long excludeId) {
        for (AiProvider p : listRaw()) {
            if (p.getName() != null && p.getName().equalsIgnoreCase(name.trim())
                    && (excludeId == null || !excludeId.equals(p.getId()))) {
                return true;
            }
        }
        return false;
    }

    private void clearDefaultMemory(Long keepId) {
        for (AiProvider p : memoryProviders) {
            if (keepId == null || !keepId.equals(p.getId())) p.setDefault(false);
        }
    }

    private void ensureOneDefaultMemory() {
        boolean has = false;
        for (AiProvider p : memoryProviders) has |= p.isDefault();
        if (!has && !memoryProviders.isEmpty()) memoryProviders.get(0).setDefault(true);
    }

    private void ensureOneDefaultJdbc() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM ai_provider WHERE is_default = 1", Integer.class);
        if (n != null && n == 0) {
            jdbc.update("UPDATE ai_provider SET is_default = 1 ORDER BY id LIMIT 1");
        }
    }

    private static AiProvider masked(AiProvider src) {
        if (src == null) return null;
        AiProvider copy = new AiProvider();
        copy.setId(src.getId());
        copy.setName(src.getName());
        copy.setProvider(src.getProvider());
        copy.setBaseUrl(src.getBaseUrl());
        copy.setApiKey(AiProvider.maskKey(src.getApiKey()));
        copy.setChatModel(src.getChatModel());
        copy.setEmbedModel(src.getEmbedModel());
        copy.setAuthHeader(src.getAuthHeader());
        copy.setAuthPrefix(src.getAuthPrefix());
        copy.setTemperature(src.getTemperature());
        copy.setMaxTokens(src.getMaxTokens());
        copy.setTimeoutMs(src.getTimeoutMs());
        copy.setMaxRetries(src.getMaxRetries());
        copy.setDefault(src.isDefault());
        copy.setEnabled(src.isEnabled());
        copy.setRemark(src.getRemark());
        copy.setUpdatedAt(src.getUpdatedAt());
        return copy;
    }

    private static Map<String, Object> row(String name, long calls, long tokens) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("name", name);
        m.put("calls", calls);
        m.put("tokens", tokens);
        return m;
    }

    private static long num(Object v) {
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    /** 场景列宽 32：模板名过长时截断，避免入库报错（保持可读前缀）。 */
    private static String truncate(String v, int max) {
        if (v == null) return null;
        return v.length() <= max ? v : v.substring(0, max);
    }

    private static Date shiftDays(int days) {
        return new Date(System.currentTimeMillis() - days * 86400000L);
    }

    private static Date startOfToday() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private static List<Map<String, Object>> groupMemory(List<UsageRow> rows, boolean byModel) {
        Map<String, long[]> agg = new LinkedHashMap<String, long[]>();
        for (UsageRow r : rows) {
            String key = byModel ? (r.model == null ? "未知" : r.model) : (r.scene == null ? "OTHER" : r.scene);
            long[] v = agg.get(key);
            if (v == null) {
                v = new long[]{0, 0};
                agg.put(key, v);
            }
            v[0] += 1;
            v[1] += r.totalTokens;
        }
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map.Entry<String, long[]> e : agg.entrySet()) {
            out.add(row(e.getKey(), e.getValue()[0], e.getValue()[1]));
        }
        out.sort((a, b) -> Long.compare(num(b.get("tokens")), num(a.get("tokens"))));
        return out.size() > 10 ? out.subList(0, 10) : out;
    }

    private static List<Map<String, Object>> trendMemory(List<UsageRow> rows, int days) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd");
        Map<String, long[]> agg = new java.util.TreeMap<String, long[]>();
        for (UsageRow r : rows) {
            String d = fmt.format(r.createdAt);
            long[] v = agg.get(d);
            if (v == null) {
                v = new long[]{0, 0};
                agg.put(d, v);
            }
            v[0] += 1;
            v[1] += r.totalTokens;
        }
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map.Entry<String, long[]> e : agg.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("date", e.getKey());
            m.put("calls", e.getValue()[0]);
            m.put("tokens", e.getValue()[1]);
            out.add(m);
        }
        return out;
    }

    private static List<Map<String, Object>> recentMemory(List<UsageRow> rows, int limit) {
        List<UsageRow> copy = new ArrayList<UsageRow>(rows);
        copy.sort((a, b) -> b.createdAt.compareTo(a.createdAt));
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (int i = 0; i < Math.min(limit, copy.size()); i++) {
            UsageRow r = copy.get(i);
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("providerName", r.providerName);
            m.put("model", r.model);
            m.put("scene", r.scene);
            m.put("promptTokens", r.promptTokens);
            m.put("completionTokens", r.completionTokens);
            m.put("totalTokens", r.totalTokens);
            m.put("latencyMs", r.latencyMs);
            m.put("success", r.success);
            m.put("errorCode", r.errorCode);
            m.put("operator", r.operator);
            m.put("createdAt", fmt.format(r.createdAt));
            out.add(m);
        }
        return out;
    }

    private static final RowMapper<AiProvider> PROVIDER = (rs, i) -> {
        AiProvider p = new AiProvider();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setProvider(rs.getString("provider"));
        p.setBaseUrl(rs.getString("base_url"));
        p.setApiKey(rs.getString("api_key"));
        p.setChatModel(rs.getString("chat_model"));
        p.setEmbedModel(rs.getString("embed_model"));
        p.setAuthHeader(rs.getString("auth_header"));
        p.setAuthPrefix(rs.getString("auth_prefix"));
        p.setTemperature(rs.getDouble("temperature"));
        p.setMaxTokens(rs.getInt("max_tokens"));
        p.setTimeoutMs(rs.getInt("timeout_ms"));
        p.setMaxRetries(rs.getInt("max_retries"));
        p.setDefault(rs.getBoolean("is_default"));
        p.setEnabled(rs.getBoolean("enabled"));
        p.setRemark(rs.getString("remark"));
        Timestamp ts = rs.getTimestamp("updated_at");
        p.setUpdatedAt(ts == null ? null : new Date(ts.getTime()));
        return p;
    };

    /** 内存用量行（JDBC 模式不参与计算，仅保持接口一致）。 */
    private static final class UsageRow {
        final String providerName;
        final String model;
        final String scene;
        final long promptTokens;
        final long completionTokens;
        final long totalTokens;
        final long latencyMs;
        final boolean success;
        final String errorCode;
        final String operator;
        final Date createdAt;

        UsageRow(String providerName, String model, String scene, long promptTokens, long completionTokens,
                 long totalTokens, long latencyMs, boolean success, String errorCode, String operator,
                 Date createdAt) {
            this.providerName = providerName;
            this.model = model;
            this.scene = scene;
            this.promptTokens = promptTokens;
            this.completionTokens = completionTokens;
            this.totalTokens = totalTokens;
            this.latencyMs = latencyMs;
            this.success = success;
            this.errorCode = errorCode;
            this.operator = operator;
            this.createdAt = createdAt;
        }
    }
}
