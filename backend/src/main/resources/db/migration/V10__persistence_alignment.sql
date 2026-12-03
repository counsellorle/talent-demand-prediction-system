-- M7 数据持久化对齐 + 采集执行落地（V10）
-- 背景：M1~M6 业务域使用内存仓储，重启即丢；本迁移补齐领域字段与表结构的差异，
--       并为采集执行新增执行记录表与幂等键，使采集结果可重复导入而不产生重复数据。
-- 依据：db-design.md 5.1.2（采集任务）/5.3（预测结果）/5.5（模型评估），
--       新增列均为领域已存在但建表时遗漏的字段，不改变既有语义（ADR-10 schema 单一事实来源）。
-- 说明：不建物理外键，关联靠索引 + 应用层校验（与 V2/V3/V5/V6 一致）。

-- 1. collection_task：对齐 CollectionTask 领域字段（来源类型/合法依据/数据源配置/执行摘要）
ALTER TABLE collection_task
    ADD COLUMN source_type      VARCHAR(32)  NULL COMMENT '来源类型（公开渠道/招聘平台公开信息/行业资料/统计公开数据/数据集文件）' AFTER cron_expr,
    ADD COLUMN legal_basis      VARCHAR(512) NULL COMMENT '合法性与合规使用说明（AC-03，采集前置条件）' AFTER source_type,
    ADD COLUMN source_config    JSON         NULL COMMENT '数据源配置（adapter/path/url/columnMapping/limits）' AFTER legal_basis,
    ADD COLUMN last_run_summary VARCHAR(512) NULL COMMENT '最近一次执行摘要（抓取/入库/跳过条数）' AFTER last_run_at;

-- 2. prediction_result：结论文本列（领域 conclusion 缺失）
ALTER TABLE prediction_result
    ADD COLUMN conclusion TEXT NULL COMMENT '结论解读（数值由确定性统计生成，文本由大模型解读或降级生成，ADR-03）' AFTER period;

-- 3. model_evaluation：模型编码/版本（表仅有 model_id，领域以 code/version 标识，便于追溯）
ALTER TABLE model_evaluation
    ADD COLUMN model_code    VARCHAR(64) NULL COMMENT '模型编码（prediction_model.model_code 快照）' AFTER model_id,
    ADD COLUMN model_version VARCHAR(64) NULL COMMENT '模型版本快照（AC-16 可追溯）' AFTER model_code;

-- 4. recruitment_demand：幂等键（采集可重复执行，AC-04 不重复入库）
--    键 = SHA-256(企业|岗位|城市|需求日期|薪资区间|来源|来源引用) 前 32 位十六进制
ALTER TABLE recruitment_demand
    ADD COLUMN record_key VARCHAR(64) NULL COMMENT '采集幂等键（AC-04 重复执行不重复入库）' AFTER position_id;
CREATE UNIQUE INDEX uk_demand_record_key ON recruitment_demand (record_key);

-- 5. enterprise：企业名唯一（去重写入依赖）
CREATE UNIQUE INDEX uk_enterprise_name ON enterprise (enterprise_name);

-- 6. collection_run 采集执行记录（新增）
--    每次执行留痕：适配器、抓取/入库/跳过/拒绝条数、失败原因（AC-04/AC-29 不静默）
CREATE TABLE IF NOT EXISTS collection_run (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    task_id         BIGINT       NOT NULL COMMENT '关联 collection_task.id',
    source_id       BIGINT                COMMENT '关联 data_source.id',
    adapter         VARCHAR(32)  NOT NULL COMMENT 'EXCEL_DATASET / CSV_DATASET / HTTP_JSON',
    status          VARCHAR(32)  NOT NULL COMMENT 'RUNNING / SUCCESS / PARTIAL / FAILED',
    started_at      DATETIME     NOT NULL COMMENT '开始时间',
    finished_at     DATETIME              COMMENT '结束时间',
    fetched_count   INT          NOT NULL DEFAULT 0 COMMENT '抓取条数',
    inserted_count  INT          NOT NULL DEFAULT 0 COMMENT '入库条数（招聘需求记录）',
    duplicate_count INT          NOT NULL DEFAULT 0 COMMENT '幂等跳过条数',
    rejected_count  INT          NOT NULL DEFAULT 0 COMMENT '校验拒绝条数（缺关键字段）',
    entity_count    INT          NOT NULL DEFAULT 0 COMMENT '新增/命中企业数',
    position_count  INT          NOT NULL DEFAULT 0 COMMENT '新增/命中岗位数',
    error_message   VARCHAR(1024)         COMMENT '失败原因（失败显式，不静默）',
    source_ref      VARCHAR(512)          COMMENT '来源引用（INV-01 可追溯）',
    triggered_by    BIGINT                COMMENT '触发人（sys_user.id）',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_id (task_id),
    KEY idx_started_at (started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采集执行记录【AC-04 幂等 / AC-29 失败不静默】';

-- 7. annual_report 年度调整报告归档（原仅内存实现，重启丢失）
CREATE TABLE IF NOT EXISTS annual_report (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    year         SMALLINT     NOT NULL COMMENT '年度',
    advice_count INT          NOT NULL DEFAULT 0 COMMENT '当年调整建议条数（INV-04 ≥4）',
    qualified    TINYINT      NOT NULL DEFAULT 0 COMMENT '是否达标（数据不足时显式不达标，不伪造）',
    gap_message  VARCHAR(512)          COMMENT '缺口说明（不达标时必填）',
    source_refs  JSON                  COMMENT '来源链路（INV-11）',
    archived_at  DATETIME              COMMENT '归档时间',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_year (year)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='年度调整报告归档【AC-22 / INV-11】';

-- 8. data_source 初始数据源（合法公开数据源，AC-03）
--    仅登记渠道与合法依据，不含任何账号或密钥；数据集文件为采购人/公开数据集导入通道。
INSERT INTO data_source(source_name, source_type, source_url, legal_basis, enabled)
SELECT '公开招聘数据集（Excel/CSV 导入）', '数据集文件', NULL,
       '由采购人提供或公开发布的招聘数据集，不含个人隐私字段；导入前已脱敏企业联系人信息，仅用于人才需求统计分析', 1
WHERE NOT EXISTS (SELECT 1 FROM data_source WHERE source_name = '公开招聘数据集（Excel/CSV 导入）');

INSERT INTO data_source(source_name, source_type, source_url, legal_basis, enabled)
SELECT '公开统计与行业报告', '统计公开数据', NULL,
       '国家统计局、行业协会等公开发布的统计年鉴与年度报告，属公开数据，可自由使用并注明出处', 1
WHERE NOT EXISTS (SELECT 1 FROM data_source WHERE source_name = '公开统计与行业报告');

INSERT INTO data_source(source_name, source_type, source_url, legal_basis, enabled)
SELECT '公开站点 JSON 接口（白名单）', '公开渠道', NULL,
       '仅访问配置白名单内的公开站点，抓取前检查 robots.txt 与站点条款，限速并只读取公开可访问的职位信息', 1
WHERE NOT EXISTS (SELECT 1 FROM data_source WHERE source_name = '公开站点 JSON 接口（白名单）');
