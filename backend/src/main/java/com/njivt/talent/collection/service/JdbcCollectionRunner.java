package com.njivt.talent.collection.service;

import com.njivt.talent.collection.adapter.CollectionAdapterRegistry;
import com.njivt.talent.collection.adapter.CollectionSourceConfig;
import com.njivt.talent.collection.adapter.FetchResult;
import com.njivt.talent.collection.domain.CollectedRecord;
import com.njivt.talent.collection.domain.CollectionRun;
import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.repository.CollectionRunRepository;
import com.njivt.talent.collection.repository.CollectionTaskRepository;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 采集执行 + 入库（M7）。
 *
 * 链路：任务合法性校验（AC-03）→ 适配器抓取 → 归一化记录 → 幂等入库
 *      （enterprise / position / recruitment_demand / skill）→ 质量评分与处理台账留痕 → 可选预测。
 *
 * 关键约束：
 * - 幂等（AC-04）：recruitment_demand.record_key 唯一，重复执行只增加 duplicate 计数，不重复入库；
 * - 可追溯（INV-01）：每条记录保留 source_channel / collected_at / source_ref；
 * - 失败显式（AC-29）：抓取或入库异常写入 collection_run.error_message 并置 FAILED，不静默吞掉。
 */
public class JdbcCollectionRunner implements CollectionRunner {

    private static final Logger log = LoggerFactory.getLogger(JdbcCollectionRunner.class);

    /** 技能词典（规则匹配，不调用大模型）：用于从职位描述抽取技能标签，作为 SKILL 维度样本来源。 */
    private static final List<String> SKILL_KEYWORDS = Arrays.asList(
            "Java", "Python", "C++", "Go", "JavaScript", "TypeScript", "SQL",
            "Spring", "Spring Boot", "Spring Cloud", "MyBatis", "Hibernate",
            "MySQL", "Oracle", "PostgreSQL", "Redis", "MongoDB", "Kafka", "RabbitMQ",
            "Hadoop", "Spark", "Flink", "Hive", "HBase", "Elasticsearch",
            "Linux", "Docker", "Kubernetes", "Jenkins", "Git",
            "Vue", "React", "Angular", "Node.js", "Element UI",
            "机器学习", "深度学习", "数据分析", "数据挖掘", "大数据", "微服务", "云原生",
            "算法", "测试", "自动化测试", "运维", "网络安全", "UI设计", "产品经理");

    private final CollectionTaskRepository taskRepository;
    private final CollectionRunRepository runRepository;
    private final CollectionAdapterRegistry adapterRegistry;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final PredictionOrchestrationService orchestration;

    public JdbcCollectionRunner(CollectionTaskRepository taskRepository,
                                CollectionRunRepository runRepository,
                                CollectionAdapterRegistry adapterRegistry,
                                JdbcTemplate jdbc,
                                TransactionTemplate transactionTemplate,
                                PredictionOrchestrationService orchestration) {
        this.taskRepository = taskRepository;
        this.runRepository = runRepository;
        this.adapterRegistry = adapterRegistry;
        this.jdbc = jdbc;
        this.transactionTemplate = transactionTemplate;
        this.orchestration = orchestration;
    }

    @Override
    public CollectionRun run(Long taskId, Long operatorId, boolean predict) {
        return run(taskId, operatorId, predict, CollectionProgressListener.NOOP);
    }

    @Override
    public CollectionRun run(Long taskId, Long operatorId, boolean predict,
                             CollectionProgressListener listener) {
        CollectionTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "采集任务不存在: " + taskId));
        if (isBlank(task.getLegalBasis())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "任务未填写合法性与合规使用说明（AC-03），拒绝执行采集");
        }
        CollectionSourceConfig config = CollectionSourceConfig.parse(task.getSourceConfig());
        listener.onProgress(5, "校验任务配置与合法依据");

        CollectionRun run = new CollectionRun();
        run.setTaskId(taskId);
        run.setSourceId(task.getSourceId());
        run.setAdapter(config.getAdapter());
        run.setStatus("RUNNING");
        run.setStartedAt(new java.util.Date());
        run.setTriggeredBy(operatorId);
        runRepository.save(run);

        task.setStatus("RUNNING");
        taskRepository.save(task);

        try {
            listener.onProgress(12, "抓取数据（" + config.getAdapter() + "）");
            FetchResult fetched = adapterRegistry.require(config.getAdapter()).fetch(config);
            run.setFetchedCount(fetched.getRawCount());
            run.setRejectedCount(fetched.getRejectedCount());
            run.setSourceRef(fetched.getSourceRef());
            listener.onProgress(40, "归一化并去重（抓取 " + fetched.getRawCount() + " 条）");

            if (fetched.getRecords().isEmpty()) {
                // 把拒绝原因带出来：否则用户只看到"没有可用记录"，不知道是缺企业名称还是表头没识别
                java.util.LinkedHashSet<String> reasons = new java.util.LinkedHashSet<>(fetched.getRejectReasons());
                String hint = reasons.isEmpty() ? "" : "；拒绝原因：" + String.join("、", reasons);
                throw new IllegalStateException("数据源未返回可用记录（抓取 " + fetched.getRawCount()
                        + " 条，拒绝 " + fetched.getRejectedCount() + " 条）" + hint
                        + "。必填列：企业名称、岗位名称；其余列可参考导入模板");
            }

            final CollectionRun current = run;
            final CollectionProgressListener progress = listener;
            IngestStats stats = transactionTemplate.execute(
                    status -> ingest(current, task, fetched.getRecords(), progress));
            listener.onProgress(95, "入库完成，正在收尾");

            run.setInsertedCount(stats.inserted);
            run.setDuplicateCount(stats.duplicate);
            run.setRejectedCount(stats.rejected + fetched.getRejectedCount());
            run.setEntityCount(stats.entities);
            run.setPositionCount(stats.positions);
            run.setStatus((stats.rejected + fetched.getRejectedCount()) > 0 ? "PARTIAL" : "SUCCESS");
            if (stats.rejected > 0) {
                run.setErrorMessage("部分记录未通过校验（缺少企业/岗位）：" + stats.rejected + " 条");
            }

            if (predict) {
                try {
                    listener.onProgress(97, "用真实数据运行预测");
                    String dimension = predictFromData(run, task);
                    if (run.getErrorMessage() == null) {
                        run.setStatus("SUCCESS");
                    }
                    log.info("采集后预测完成: runId={}, dimension={}", run.getId(), dimension);
                } catch (Exception pe) {
                    // 采集已成功，预测失败不回滚数据，但必须显式告知（不静默）
                    run.setStatus("PARTIAL");
                    run.setErrorMessage(append(run.getErrorMessage(),
                            "采集成功，但用采集数据预测失败: " + shortMessage(pe)));
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            run.setStatus("FAILED");
            run.setErrorMessage(shortMessage(e));
            log.warn("采集执行失败: taskId={}, adapter={}, err={}", taskId, run.getAdapter(), e.getMessage());
        } finally {
            run.setFinishedAt(new java.util.Date());
            runRepository.save(run);

            task.setStatus("IDLE");
            task.setLastRunAt(new java.util.Date());
            task.setLastRunSummary(summary(run));
            taskRepository.save(task);
            listener.onProgress(100, "采集完成：" + run.getStatus());
        }
        return run;
    }

    private String summary(CollectionRun run) {
        return "抓取 " + run.getFetchedCount() + " 条，入库 " + run.getInsertedCount()
                + " 条，重复跳过 " + run.getDuplicateCount() + " 条，拒绝 " + run.getRejectedCount()
                + " 条；企业 " + run.getEntityCount() + " 家，岗位 " + run.getPositionCount()
                + " 个；状态 " + run.getStatus();
    }

    // ---------------------------------------------------------------- 入库

    private IngestStats ingest(CollectionRun run, CollectionTask task, List<CollectedRecord> records,
                               CollectionProgressListener listener) {
        IngestStats stats = new IngestStats();
        Timestamp now = new Timestamp(System.currentTimeMillis());
        String channel = isBlank(task.getSourceType()) ? "公开招聘数据集" : task.getSourceType();

        Map<String, CollectedRecord> unique = new LinkedHashMap<String, CollectedRecord>();
        for (CollectedRecord record : records) {
            if (!record.isUsable()) {
                stats.rejected++;
                continue;
            }
            String key = recordKey(record);
            if (unique.containsKey(key)) {
                stats.duplicate++;
            } else {
                unique.put(key, record);
            }
        }
        if (unique.isEmpty()) {
            throw new IllegalStateException("没有通过校验的记录（缺少企业名称或岗位名称）");
        }

        listener.onProgress(48, "企业入库（" + unique.size() + " 条去重记录）");
        Map<String, Long> enterpriseIds = upsertEnterprises(unique, channel, now, stats);
        listener.onProgress(62, "岗位入库（企业 " + stats.entities + " 家）");
        Map<String, Long> positionIds = upsertPositions(unique, enterpriseIds, channel, now, stats);
        listener.onProgress(76, "招聘需求入库（岗位 " + stats.positions + " 个）");
        insertDemands(unique, positionIds, channel, now, stats);
        listener.onProgress(88, "技能抽取与入库（新增需求 " + stats.inserted + " 条）");
        insertSkills(unique, positionIds, channel, now, stats);
        recordQuality(run, unique.values(), stats);
        return stats;
    }

    /** 企业：按名称去重，缺失的批量插入后回查主键。 */
    private Map<String, Long> upsertEnterprises(Map<String, CollectedRecord> unique, String channel,
                                                Timestamp now, IngestStats stats) {
        Map<String, CollectedRecord> firstByName = new LinkedHashMap<String, CollectedRecord>();
        for (CollectedRecord record : unique.values()) {
            if (!firstByName.containsKey(record.getEnterpriseName())) {
                firstByName.put(record.getEnterpriseName(), record);
            }
        }
        Map<String, Long> ids = new HashMap<String, Long>();
        List<String> names = new ArrayList<String>(firstByName.keySet());
        for (int i = 0; i < names.size(); i += 500) {
            List<String> chunk = names.subList(i, Math.min(i + 500, names.size()));
            StringBuilder in = new StringBuilder();
            for (int k = 0; k < chunk.size(); k++) {
                in.append(k == 0 ? "?" : ",?");
            }
            List<Object> args = new ArrayList<Object>(chunk);
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, enterprise_name FROM enterprise WHERE enterprise_name IN (" + in + ")", args.toArray());
            for (Map<String, Object> row : rows) {
                ids.put(String.valueOf(row.get("enterprise_name")), ((Number) row.get("id")).longValue());
            }
        }

        List<Object[]> inserts = new ArrayList<Object[]>();
        for (Map.Entry<String, CollectedRecord> e : firstByName.entrySet()) {
            if (ids.containsKey(e.getKey())) {
                continue;
            }
            CollectedRecord r = e.getValue();
            inserts.add(new Object[]{r.getEnterpriseName(), r.getProvince(), r.getCity(), r.getIndustry(),
                    channel, now, "collect:" + r.getSourceRef()});
        }
        if (!inserts.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO enterprise(enterprise_name, region_province, region_city, industry,"
                    + " source_channel, collected_at, source_ref) VALUES(?,?,?,?,?,?,?)", inserts);
            // 回查新增主键（批量插入无法逐条拿 key）
            for (Object[] row : inserts) {
                List<Long> found = jdbc.queryForList(
                        "SELECT id FROM enterprise WHERE enterprise_name = ?", Long.class, row[0]);
                if (!found.isEmpty()) {
                    ids.put((String) row[0], found.get(0));
                }
            }
            stats.entities = inserts.size();
        }
        return ids;
    }

    /** 岗位：key = 岗位名 + 区域（城市优先），区域为空也允许。 */
    private Map<String, Long> upsertPositions(Map<String, CollectedRecord> unique, Map<String, Long> enterpriseIds,
                                              String channel, Timestamp now, IngestStats stats) {
        Map<String, CollectedRecord> firstByKey = new LinkedHashMap<String, CollectedRecord>();
        for (CollectedRecord record : unique.values()) {
            String key = positionKey(record);
            if (!firstByKey.containsKey(key)) {
                firstByKey.put(key, record);
            }
        }

        Map<String, Long> ids = new HashMap<String, Long>();
        for (Map<String, Object> row : jdbc.queryForList("SELECT id, position_name, region FROM `position`")) {
            String region = row.get("region") == null ? "" : String.valueOf(row.get("region"));
            ids.put(String.valueOf(row.get("position_name")) + "\u0001" + region,
                    ((Number) row.get("id")).longValue());
        }

        List<Object[]> inserts = new ArrayList<Object[]>();
        List<String> insertKeys = new ArrayList<String>();
        for (Map.Entry<String, CollectedRecord> e : firstByKey.entrySet()) {
            if (ids.containsKey(e.getKey())) {
                continue;
            }
            CollectedRecord r = e.getValue();
            String region = regionOf(r);
            inserts.add(new Object[]{r.getPositionName(), r.getDescription(), region,
                    channel, now, "collect:" + r.getSourceRef()});
            insertKeys.add(e.getKey());
        }
        if (!inserts.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO `position`(position_name, engineering_competence, region,"
                    + " source_channel, collected_at, source_ref) VALUES(?,?,?,?,?,?)", inserts);
            for (int i = 0; i < inserts.size(); i++) {
                Object[] row = inserts.get(i);
                List<Long> found = jdbc.queryForList(
                        "SELECT id FROM `position` WHERE position_name = ? AND (region = ? OR (region IS NULL AND ? = ''))",
                        Long.class, row[0], row[2], row[2]);
                if (!found.isEmpty()) {
                    ids.put(insertKeys.get(i), found.get(0));
                }
            }
            stats.positions = inserts.size();
        }
        return ids;
    }

    /**
     * 招聘需求：先查出已存在的幂等键，只插入新键。
     * 不用 batchUpdate 返回码统计（部分驱动返回 SUCCESS_NO_INFO，会把新增误记为重复），
     * 也不依赖 COUNT 差值（事务内一致性读可能读不到本事务新增），按"实际提交的批大小"计数。
     */
    private void insertDemands(Map<String, CollectedRecord> unique, Map<String, Long> positionIds,
                               String channel, Timestamp now, IngestStats stats) {
        Set<String> existing = existingDemandKeys(unique.keySet());
        List<Object[]> batch = new ArrayList<Object[]>();
        for (Map.Entry<String, CollectedRecord> e : unique.entrySet()) {
            CollectedRecord r = e.getValue();
            Long positionId = positionIds.get(positionKey(r));
            if (positionId == null) {
                stats.rejected++;
                continue;
            }
            if (existing.contains(e.getKey())) {
                stats.duplicate++;
                continue;
            }
            batch.add(new Object[]{positionId, e.getKey(), r.getEducation(), r.getExperience(),
                    r.getSalaryMin(), r.getSalaryMax(), r.getHeadcount(),
                    r.getDemandDate() == null ? null : Date.valueOf(r.getDemandDate()),
                    channel, now, "collect:" + r.getSourceRef()});
        }
        if (batch.isEmpty()) {
            log.info("demand ingest: unique={}, existing={}, batch=0, duplicate={}, rejected={}",
                    unique.size(), existing.size(), stats.duplicate, stats.rejected);
            return;
        }
        for (int i = 0; i < batch.size(); i += 500) {
            List<Object[]> chunk = batch.subList(i, Math.min(i + 500, batch.size()));
            jdbc.batchUpdate("INSERT IGNORE INTO recruitment_demand(position_id, record_key,"
                    + " education, experience, salary_min, salary_max, headcount, demand_date,"
                    + " source_channel, collected_at, source_ref) VALUES(?,?,?,?,?,?,?,?,?,?,?)", chunk);
        }
        stats.inserted += batch.size();
        log.info("demand ingest: unique={}, existing={}, batch={}, inserted={}",
                unique.size(), existing.size(), batch.size(), stats.inserted);
    }

    private Set<String> existingDemandKeys(java.util.Collection<String> keys) {
        Set<String> existing = new HashSet<String>();
        List<String> all = new ArrayList<String>(keys);
        for (int i = 0; i < all.size(); i += 500) {
            List<String> chunk = all.subList(i, Math.min(i + 500, all.size()));
            StringBuilder in = new StringBuilder();
            for (int k = 0; k < chunk.size(); k++) {
                in.append(k == 0 ? "?" : ",?");
            }
            List<String> found = jdbc.queryForList(
                    "SELECT record_key FROM recruitment_demand WHERE record_key IN (" + in + ")",
                    String.class, chunk.toArray());
            existing.addAll(found);
        }
        return existing;
    }

    /** 技能：规则词典从职位描述抽取，按（岗位, 技能）去重后写入 skill 表。 */
    private void insertSkills(Map<String, CollectedRecord> unique, Map<String, Long> positionIds,
                              String channel, Timestamp now, IngestStats stats) {
        Map<Long, Set<String>> byPosition = new LinkedHashMap<Long, Set<String>>();
        for (CollectedRecord r : unique.values()) {
            if (isBlank(r.getDescription())) {
                continue;
            }
            Long positionId = positionIds.get(positionKey(r));
            if (positionId == null) {
                continue;
            }
            Set<String> skills = byPosition.get(positionId);
            if (skills == null) {
                skills = new LinkedHashSet<String>();
                byPosition.put(positionId, skills);
            }
            skills.addAll(extractSkills(r.getDescription()));
        }
        if (byPosition.isEmpty()) {
            return;
        }

        Set<String> existing = new HashSet<String>();
        for (Map<String, Object> row : jdbc.queryForList("SELECT position_id, skill_requirement FROM skill")) {
            existing.add(((Number) row.get("position_id")).longValue() + "\u0001" + row.get("skill_requirement"));
        }

        List<Object[]> inserts = new ArrayList<Object[]>();
        for (Map.Entry<Long, Set<String>> e : byPosition.entrySet()) {
            for (String skill : e.getValue()) {
                String key = e.getKey() + "\u0001" + skill;
                if (existing.contains(key)) {
                    continue;
                }
                existing.add(key);
                inserts.add(new Object[]{e.getKey(), skill, channel, now, "collect:skill"});
            }
        }
        if (!inserts.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO skill(position_id, skill_requirement, source_channel, collected_at, source_ref)"
                    + " VALUES(?,?,?,?,?)", inserts);
        }
    }

    static List<String> extractSkills(String description) {
        List<String> found = new ArrayList<String>();
        if (description == null) {
            return found;
        }
        String text = description.replace('\u3000', ' ');
        for (String keyword : SKILL_KEYWORDS) {
            if (containsSkill(text, keyword)) {
                found.add(keyword);
            }
        }
        return found;
    }

    /** 英文技能按词边界匹配，避免 "Go" 命中 "Google"；中文直接包含。 */
    private static boolean containsSkill(String text, String keyword) {
        if (keyword.matches(".*[\\u4e00-\\u9fa5].*")) {
            return text.contains(keyword);
        }
        return java.util.regex.Pattern.compile("(?<![A-Za-z])" + java.util.regex.Pattern.quote(keyword)
                + "(?![A-Za-z])", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text).find();
    }

    /** 质量评分与处理台账：完整率写入 data_quality，处理动作写入 processing_ledger（INV-02/INV-11）。 */
    private void recordQuality(CollectionRun run, java.util.Collection<CollectedRecord> records, IngestStats stats) {
        int n = records.size();
        if (n == 0) {
            return;
        }
        int filled = 0;
        for (CollectedRecord r : records) {
            if (!isBlank(r.getCity())) filled++;
            if (r.getSalaryMin() != null) filled++;
            if (!isBlank(r.getEducation())) filled++;
            if (r.getDemandDate() != null) filled++;
        }
        BigDecimal score = new BigDecimal(filled)
                .multiply(new BigDecimal(100))
                .divide(new BigDecimal(n * 4), 2, BigDecimal.ROUND_HALF_UP);
        Timestamp now = new Timestamp(System.currentTimeMillis());
        jdbc.update("INSERT INTO data_quality(biz_type, biz_id, score, issues, checked_at) VALUES(?,?,?,?,?)",
                "COLLECTION_RUN", run.getId(), score,
                "{\"city\":\"非空率统计\",\"salary\":\"非空率统计\",\"education\":\"非空率统计\",\"demandDate\":\"非空率统计\"}",
                now);
        jdbc.update("INSERT INTO processing_ledger(biz_type, biz_id, action, detail, operator, processed_at)"
                        + " VALUES(?,?,?,?,?,?)",
                "COLLECTION_RUN", run.getId(), "COLLECT_INGEST",
                "{\"inserted\":" + stats.inserted + ",\"duplicate\":" + stats.duplicate
                        + ",\"rejected\":" + stats.rejected + ",\"entities\":" + stats.entities
                        + ",\"positions\":" + stats.positions + ",\"qualityScore\":" + score + "}",
                "system", now);
    }

    // ---------------------------------------------------------------- 预测联动

    /**
     * 用采集到的真实数据跑一次预测：按月份聚合需求量，维度可选 POSITION / REGION / SKILL。
     * 只取总量前 10 的维度值，避免样本爆炸；数据不足由编排层显式失败（不臆造）。
     */
    private String predictFromData(CollectionRun run, CollectionTask task) {
        String dimension = DimensionType.POSITION.name();
        if (task.getSourceConfig() != null && task.getSourceConfig().contains("dimension")) {
            String cfg = task.getSourceConfig().toUpperCase();
            for (DimensionType type : new DimensionType[]{DimensionType.POSITION, DimensionType.REGION, DimensionType.SKILL}) {
                if (cfg.contains("\"DIMENSION\":\"" + type.name() + "\"")) {
                    dimension = type.name();
                }
            }
        }
        List<DemandSample> samples = buildSamples(dimension, run);
        if (samples.size() < 3) {
            throw new IllegalStateException("采集数据不足以形成趋势（可用样本 " + samples.size() + " 条，至少 3 条）");
        }
        orchestration.run(DimensionType.valueOf(dimension), samples);
        return dimension;
    }

    private List<DemandSample> buildSamples(String dimension, CollectionRun run) {
        String sql;
        if (DimensionType.SKILL.name().equals(dimension)) {
            sql = "SELECT DATE_FORMAT(d.demand_date,'%Y-%m') AS p, s.skill_requirement AS v, COUNT(*) AS c"
                    + " FROM recruitment_demand d JOIN skill s ON s.position_id = d.position_id"
                    + " WHERE d.demand_date IS NOT NULL AND s.skill_requirement IS NOT NULL"
                    + " GROUP BY p, v";
        } else if (DimensionType.REGION.name().equals(dimension)) {
            sql = "SELECT DATE_FORMAT(d.demand_date,'%Y-%m') AS p, p.region AS v, COUNT(*) AS c"
                    + " FROM recruitment_demand d JOIN `position` p ON p.id = d.position_id"
                    + " WHERE d.demand_date IS NOT NULL AND p.region IS NOT NULL AND p.region <> ''"
                    + " GROUP BY p, v";
        } else {
            sql = "SELECT DATE_FORMAT(d.demand_date,'%Y-%m') AS p, p.position_name AS v, COUNT(*) AS c"
                    + " FROM recruitment_demand d JOIN `position` p ON p.id = d.position_id"
                    + " WHERE d.demand_date IS NOT NULL"
                    + " GROUP BY p, v";
        }

        final List<Map<String, Object>> rows = jdbc.queryForList(sql);
        Map<String, Long> totals = new HashMap<String, Long>();
        for (Map<String, Object> row : rows) {
            String value = (String) row.get("v");
            Number count = (Number) row.get("c");
            if (value == null || count == null) {
                continue;
            }
            Long prev = totals.get(value);
            totals.put(value, (prev == null ? 0L : prev) + count.longValue());
        }
        List<String> topValues = new ArrayList<String>();
        List<Map.Entry<String, Long>> entries = new ArrayList<Map.Entry<String, Long>>(totals.entrySet());
        entries.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        for (int i = 0; i < entries.size() && i < 10; i++) {
            topValues.add(entries.get(i).getKey());
        }

        String sourceRef = "collection_run#" + run.getId();
        Timestamp collectedAt = new Timestamp(System.currentTimeMillis());
        List<DemandSample> samples = new ArrayList<DemandSample>();
        for (Map<String, Object> row : rows) {
            String period = (String) row.get("p");
            String value = (String) row.get("v");
            Number count = (Number) row.get("c");
            if (period == null || value == null || count == null || !topValues.contains(value)) {
                continue;
            }
            samples.add(new DemandSample(period, value, count.intValue(), "公开招聘数据集",
                    collectedAt, sourceRef));
        }
        return samples;
    }

    // ---------------------------------------------------------------- 工具

    static String recordKey(CollectedRecord r) {
        String raw = nz(r.getEnterpriseName()) + "|" + nz(r.getPositionName()) + "|" + nz(r.getCity())
                + "|" + nz(r.getRegion()) + "|" + (r.getDemandDate() == null ? "" : r.getDemandDate().toString())
                + "|" + (r.getSalaryMin() == null ? "" : r.getSalaryMin().toPlainString())
                + "|" + (r.getSalaryMax() == null ? "" : r.getSalaryMax().toPlainString())
                + "|" + nz(r.getSourceRef());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                sb.append(String.format("%02x", bytes[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("计算采集幂等键失败", e);
        }
    }

    private static String positionKey(CollectedRecord r) {
        return r.getPositionName() + "\u0001" + regionOf(r);
    }

    private static String regionOf(CollectedRecord r) {
        if (!isBlank(r.getCity())) {
            return r.getCity().trim();
        }
        return r.getRegion() == null ? "" : r.getRegion().trim();
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    private static boolean isBlank(String v) {
        return v == null || v.trim().isEmpty();
    }

    private static String shortMessage(Throwable e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return msg.length() > 900 ? msg.substring(0, 900) : msg;
    }

    private static String append(String base, String extra) {
        if (base == null || base.trim().isEmpty()) {
            return extra;
        }
        return base + "；" + extra;
    }

    /** 单次入库计数。 */
    private static final class IngestStats {
        private int inserted;
        private int duplicate;
        private int rejected;
        private int entities;
        private int positions;
    }
}
