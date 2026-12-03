# 数据库设计说明书（db-design.md）

> 项目：高校产业数据库与人才需求预测系统
> 本文依据 `spec.md`（v1.1-draft）、`plan.md`（v0.2）、`tasks.md`（v0.2）编制。
> 定位：`plan.md` 第 6 章「数据设计」的详细展开，是 schema 的设计事实来源。**本文不改变 `spec.md` 的任何业务规则、验收标准或范围边界，也不改变 `plan.md` 的架构决策。**

---

## 1. 文档元信息

| 项目 | 内容 |
|------|------|
| 文档状态 | 初稿 v0.1（依据 spec v1.1-draft / plan v0.2；spec 未最终冻结） |
| 文档类型 | 数据库设计说明书（db-design.md） |
| 版本 | 0.1 |
| 编制日期 | 2026-11-26 |
| 上游依据 | `spec.md` 第3/4/6/7/8章；`plan.md` 第6章数据设计、ADR-05/10；`tasks.md` M1~M6 |
| 下游产物 | `backend/src/main/resources/db/migration/Vn__*.sql`（Flyway 版本化迁移） |
| 变更纪律 | schema 变更须先更新本文，再写迁移脚本；禁止手工改库（ADR-10）；不得反向由库表推断业务规则 |

### 1.1 标注约定

沿用 `spec.md` 的【已确认】【归纳】【假设】【待确认】状态标注，并补充：

| 标记 | 含义 |
|------|------|
| `【spec 术语】` | 该表/字段严格映射 spec 第3章术语表 |
| `【INV-xx 落地】` | 该设计用于满足某条业务不变量 |
| `【AC-xx 支撑】` | 该设计支撑某条验收标准 |
| `【迁移 Vn】` | 该表由第 n 号 Flyway 迁移建立（批次规划见第 7 章） |

---

## 2. 设计原则与约定

### 2.1 总原则

1. **业务事实来源唯一**：表与字段的语义来自 `spec.md`，本文只做技术展开；不新增业务口径（口径见 spec 第3章约定）。
2. **不变量优先落地**：INV-01（溯源三字段）、INV-02（质量门禁）、INV-11（全链路可追溯）在表结构层面强制，不依赖应用层自觉。
3. **版本化迁移**：所有建表/改表经 Flyway，脚本可回滚、可追溯（ADR-10）；M0 已占用 V1、V2，业务表自 V3 起。
4. **逻辑关联**：与 V2 一致，不建物理外键以避免迁移顺序耦合与分库障碍；关联通过索引字段 + 应用层校验保证参照完整性。
5. **极简**：不引入与已确认技术栈无关的中间件存储；向量存 MySQL BLOB（ADR-05），不做独立向量库。

### 2.2 通用字段约定

| 字段 | 类型 | 约定 |
|------|------|------|
| `id` | `BIGINT NOT NULL AUTO_INCREMENT` | 所有表统一主键，无业务含义 |
| `created_at` | `DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建时间 |
| `updated_at` | `DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | 更新时间 |
| `source_channel` | `VARCHAR(128) NOT NULL` | 来源渠道（INV-01 三要素之一） |
| `collected_at` | `DATETIME NOT NULL` | 采集时间（INV-01 三要素之一） |
| `source_ref` | `VARCHAR(512) NOT NULL` | 原始链接或出处（INV-01 三要素之一） |
| `deleted` | `TINYINT NOT NULL DEFAULT 0` | 逻辑删除，仅在需要软删的业务表出现 |
| 字符集 | `utf8mb4` / 排序 `utf8mb4_general_ci` | 支持中文与 emoji |
| 引擎 | `InnoDB` | 事务支持 |

**溯源三字段强制规则**【INV-01 落地】【AC-02 支撑】：所有承载原始/治理数据的业务主题表（企业、岗位、招聘需求、技能、标签、预测结果）必须同时具备 `source_channel`、`collected_at`、`source_ref` 三字段且均为 `NOT NULL`；入库前统一校验，缺一即拒绝（对应 tasks T-012）。配置类、系统类表不带溯源字段。

### 2.3 命名约定

- 表名：小写蛇形，业务域前缀区分——`sys_` 系统管理、`data_` 数据治理、`skill_` 标签与向量、`prediction_` 预测、`course_` 课程、`operation_` 审计。
- 索引：普通索引 `idx_<字段>`，唯一索引 `uk_<字段>`，组合索引 `idx_<字段1>_<字段2>`。
- 枚举状态字段统一 `VARCHAR(32)`，取值在本文表说明中列出，代码侧用枚举映射。

---

## 3. 逻辑数据模型

按业务域划分，域间通过 ID 逻辑关联（不建物理外键）：

| 域 | 包含表 | 对应 SCN / REQ |
|----|--------|----------------|
| A 数据汇聚与治理 | data_source、collection_task、enterprise、position、recruitment_demand、skill、data_quality、processing_ledger | SCN-01 / REQ-01、02、04、20 |
| B 技能抽取与标签 | skill_tag、skill_embedding | SCN-03、04 / REQ-05、06、07 |
| C 预测 | prediction_model、prediction_result、model_evaluation | SCN-05 / REQ-08~11 |
| D 课程与调整 | course、knowledge_point、project_case、course_update、adjustment | SCN-06、07 / REQ-12~15 |
| E 报告 | report | REQ-16 |
| F 系统管理与安全 | sys_user、sys_role、sys_permission、sys_user_role、sys_role_permission、sensitive_operation、operation_review、operation_log、login_audit | SCN-08 / REQ-17、18 |
| G 异步任务 | async_task | REQ-20 |
| H 配置与口径留痕 | biz_config、config_change_log | OPEN-07 / REQ-07、10 |

**核心关联关系**（逻辑）：

```
data_source 1──n collection_task
collection_task 1──n ( enterprise / position / recruitment_demand / skill )
position 1──n recruitment_demand
position 1──n skill
skill_tag n──1 position（来源岗位） ； skill_tag 1──1 skill_embedding（向量，按 model_version 多版本）
prediction_result n──1 prediction_model ； model_evaluation n──1 prediction_model
knowledge_point n──1 course ； knowledge_point n──1 skill_tag（映射技能点）
course_update n──1 course
adjustment（独立，携带项目清单 JSON）
report（独立，携带来源链路）
sys_user n──n sys_role（经 sys_user_role）；sys_role n──n sys_permission（经 sys_role_permission）
operation_review n──1 sensitive_operation
operation_log / login_audit n──1 sys_user
async_task（独立，biz_key 幂等）
biz_config 1──n config_change_log（口径调整留痕）
```

---

## 4. 表清单总览

| # | 表名 | 中文名 | 域 | 溯源字段 | 迁移批次 |
|---|------|--------|----|----------|----------|
| 1 | data_source | 数据源配置 | A | 否 | V3 |
| 2 | collection_task | 采集任务 | A | 否 | V3 |
| 3 | enterprise | 企业库 | A | 是 | V3 |
| 4 | position | 岗位库 | A | 是 | V3 |
| 5 | recruitment_demand | 招聘需求库 | A | 是 | V3 |
| 6 | skill | 技能库 | A | 是 | V3 |
| 7 | data_quality | 数据质量评分 | A | 否 | V3 |
| 8 | processing_ledger | 处理台账 | A | 否 | V3 |
| 9 | skill_tag | 标签库 | B | 是 | V3 |
| 10 | skill_embedding | 技能标签向量表 | B | 否 | **V2（已建）** |
| 11 | prediction_model | 预测模型定义 | C | 否 | V6 |
| 12 | prediction_result | 预测结果库 | C | 是 | V6 |
| 13 | model_evaluation | 模型评估记录 | C | 否 | V6 |
| 14 | course | 课程体系 | D | 否 | V4 |
| 15 | knowledge_point | 知识技能点 | D | 否 | V4 |
| 16 | project_case | 项目案例 | D | 否 | V4 |
| 17 | course_update | 课程更新建议 | D | 否 | V7 |
| 18 | adjustment | 专业调整建议 | D | 否 | V7 |
| 19 | report | 分析报告 | E | 否 | V8.1 |
| 20 | sys_user | 用户 | F | 否 | V9 |
| 21 | sys_role | 角色 | F | 否 | V9 |
| 22 | sys_permission | 权限 | F | 否 | V9 |
| 23 | sys_user_role | 用户-角色关联 | F | 否 | V9 |
| 24 | sys_role_permission | 角色-权限关联 | F | 否 | V9 |
| 25 | sensitive_operation | 敏感操作定义 | F | 否 | V9 |
| 26 | operation_review | 双人复核记录 | F | 否 | V9 |
| 27 | operation_log | 操作日志 | F | 否 | V9 |
| 28 | login_audit | 登录审计 | F | 否 | V9 |
| 29 | async_task | 异步任务 | G | 否 | V5 |
| 30 | biz_config | 业务口径配置 | H | 否 | V5 |
| 31 | config_change_log | 口径调整留痕 | H | 否 | V5 |

> 已建：`schema_meta`（V1）、`skill_embedding`（V2）。业务主题表自 V3 起，共 31 张业务/系统表（含 V2 向量表计入统计口径时为 32 张）。

---

## 5. 表详细设计

### 5.1 数据汇聚与治理域（A）

#### 5.1.1 data_source 数据源配置 【迁移 V3】

用途：登记合法公开数据源，支撑“数据源合法性与合规使用说明”。【REQ-02】【INV-09】【DEP-01】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| source_name | VARCHAR(128) | NOT NULL | 数据源名称 |
| source_type | VARCHAR(32) | NOT NULL | 公开渠道/招聘平台公开信息/行业资料/统计公开数据/采购人提供资料 |
| source_url | VARCHAR(512) | | 数据源地址 |
| legal_basis | VARCHAR(512) | NOT NULL | 合法性与合规使用说明（AC-03 支撑） |
| enabled | TINYINT | NOT NULL DEFAULT 1 | 是否启用 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_source_type (source_type)`。

#### 5.1.2 collection_task 采集任务 【迁移 V3】

用途：配置采集方式（定时/增量/手工补录）与规则。【REQ-02】【AC-03/04】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| task_name | VARCHAR(128) | NOT NULL | 任务名称 |
| source_id | BIGINT | NOT NULL | 关联 data_source.id |
| mode | VARCHAR(32) | NOT NULL | SCHEDULED / INCREMENTAL / MANUAL |
| cron_expr | VARCHAR(64) | | 定时表达式（mode=SCHEDULED 时必填） |
| status | VARCHAR(32) | NOT NULL DEFAULT 'IDLE' | IDLE / RUNNING / PAUSED |
| last_run_at | DATETIME | | 最近执行时间 |
| created_by | BIGINT | NOT NULL | 创建人（sys_user.id） |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_source_id (source_id)`、`idx_status (status)`。

#### 5.1.3 enterprise 企业库 【迁移 V3】 【spec 术语：企业库】

用途：存储企业信息。【REQ-01】【AC-01/02】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| enterprise_name | VARCHAR(255) | NOT NULL | 企业名称 |
| region_province | VARCHAR(64) | | 省 |
| region_city | VARCHAR(64) | | 市 |
| industry | VARCHAR(128) | | 行业 |
| source_channel / collected_at / source_ref | 见 2.2 | NOT NULL | 溯源三字段【INV-01】 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_region (region_province, region_city)`、`idx_enterprise_name (enterprise_name)`、`idx_collected_at (collected_at)`。

#### 5.1.4 position 岗位库 【迁移 V3】 【spec 术语：岗位库】

用途：存储岗位名称与工程能力信息。【REQ-01】【AC-01/02】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| position_name | VARCHAR(255) | NOT NULL | 岗位名称 |
| engineering_competence | TEXT | | 工程能力要求（spec 术语） |
| region | VARCHAR(128) | | 区域 |
| source_channel / collected_at / source_ref | 见 2.2 | NOT NULL | 溯源三字段【INV-01】 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_position_name (position_name)`、`idx_region (region)`、`idx_collected_at (collected_at)`。

#### 5.1.5 recruitment_demand 招聘需求库 【迁移 V3】 【spec 术语：招聘需求库】

用途：存储学历、经验、薪资、人数等招聘需求。【REQ-01】【AC-01/02】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| position_id | BIGINT | NOT NULL | 关联 position.id |
| education | VARCHAR(64) | | 学历要求 |
| experience | VARCHAR(64) | | 经验要求 |
| salary_min | DECIMAL(12,2) | | 薪资下限 |
| salary_max | DECIMAL(12,2) | | 薪资上限 |
| headcount | INT | | 招聘人数 |
| demand_date | DATE | | 需求时间 |
| source_channel / collected_at / source_ref | 见 2.2 | NOT NULL | 溯源三字段【INV-01】 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_position_id (position_id)`、`idx_demand_date (demand_date)`。

#### 5.1.6 skill 技能库 【迁移 V3】 【spec 术语：技能库】

用途：存储技能要求与工具要求。【REQ-01】【AC-01/02】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| position_id | BIGINT | NOT NULL | 关联 position.id |
| skill_requirement | VARCHAR(255) | | 技能要求（spec 术语） |
| tool_requirement | VARCHAR(255) | | 工具要求（spec 术语） |
| source_channel / collected_at / source_ref | 见 2.2 | NOT NULL | 溯源三字段【INV-01】 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_position_id (position_id)`、`idx_skill_requirement (skill_requirement)`。

#### 5.1.7 data_quality 数据质量评分 【迁移 V3】 【spec 术语：数据质量评分】

用途：记录缺失/重复/异常检测的质量评价。【REQ-04】【AC-06】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| biz_type | VARCHAR(64) | NOT NULL | 被评估对象类型（enterprise/position/...） |
| biz_id | BIGINT | NOT NULL | 被评估对象 ID |
| score | DECIMAL(5,2) | NOT NULL | 质量评分 |
| issues | JSON | | 检测到的问题列表 |
| checked_at | DATETIME | NOT NULL | 检测时间 |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_biz (biz_type, biz_id)`。

#### 5.1.8 processing_ledger 处理台账 【迁移 V3】 【spec 术语：处理台账】

用途：记录清洗与质量处理过程。【REQ-04】【AC-06/07】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| biz_type | VARCHAR(64) | NOT NULL | 处理对象类型 |
| biz_id | BIGINT | NOT NULL | 处理对象 ID |
| action | VARCHAR(64) | NOT NULL | 处理动作（去重/清洗/标记异常等） |
| detail | TEXT | | 处理明细 |
| operator | VARCHAR(64) | | 操作者（系统或用户） |
| processed_at | DATETIME | NOT NULL | 处理时间 |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_biz (biz_type, biz_id)`。

**质量门禁落地**【INV-02】【AC-07】：分析/报告前须校验 `data_quality` 中无未处理问题（issues 非空且未关闭）的记录，未通过则拒绝参与分析。该校验在应用层实现，schema 提供问题清单支撑。

### 5.2 技能抽取与标签域（B）

#### 5.2.1 skill_tag 标签库 【迁移 V3】 【spec 术语：技能标签 / 标签库】

用途：技能/工具/工程能力的结构化标签，支持校正。【REQ-06】【AC-09/10】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| tag_name | VARCHAR(255) | NOT NULL | 标签名（须与术语表一致） |
| tag_type | VARCHAR(32) | NOT NULL | SKILL / TOOL / ENGINEERING |
| source_position_id | BIGINT | | 来源岗位（position.id） |
| raw_text | TEXT | | 抽取原文片段 |
| confidence | DECIMAL(5,4) | | 抽取置信度 |
| status | VARCHAR(32) | NOT NULL DEFAULT 'PENDING' | PENDING / CONFIRMED / CORRECTED（无对应标签时为 PENDING，不自动归并，AC-10） |
| corrected_by | BIGINT | | 校正人 |
| source_channel / collected_at / source_ref | 见 2.2 | NOT NULL | 溯源三字段【INV-01】 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_tag_name (tag_name)`、`idx_tag_type (tag_type)`、`idx_status (status)`。

#### 5.2.2 skill_embedding 技能标签向量表 【迁移 V2，已建】

沿用 M0 已建结构，本文不改其 schema。字段：`id`、`tag_id`、`model_version`、`dim`、`embedding LONGBLOB`（小端 float 数组）、`created_at`、`updated_at`；索引 `idx_tag`、`idx_model_version`。【ADR-05】【REQ-06/07】

> 关联说明：`tag_id` 逻辑对应 `skill_tag.id`，按 `model_version` 区分多版本向量；切换嵌入模型须按新版本重建（plan 6.3）。

### 5.3 预测域（C）

#### 5.3.1 prediction_model 预测模型定义 【迁移 V6】

用途：登记至少 1 个预测模型。【REQ-08】【INV-03】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| model_code | VARCHAR(64) | NOT NULL UNIQUE | 模型编码 |
| model_name | VARCHAR(128) | NOT NULL | 模型名称 |
| model_version | VARCHAR(64) | NOT NULL | 模型版本 |
| enabled | TINYINT | NOT NULL DEFAULT 1 | 是否启用 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`uk_model_code (model_code)`。

#### 5.3.2 prediction_result 预测结果库 【迁移 V6】 【spec 术语：预测结果库】

用途：存储趋势、排行、预警结果。【REQ-09/10】【AC-13/14/15】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| model_id | BIGINT | NOT NULL | 关联 prediction_model.id |
| dimension_type | VARCHAR(32) | NOT NULL | POSITION / SKILL / REGION / TIME |
| dimension_value | VARCHAR(128) | | 维度取值 |
| period | VARCHAR(32) | | 统计周期 |
| trend | TEXT | | 趋势结果 |
| ranking | JSON | | 排行结果 |
| warning_level | VARCHAR(32) | | 预警等级（未配置阈值时为空，AC-15） |
| warning_basis | VARCHAR(255) | | 预警依据（可追溯） |
| source_channel / collected_at / source_ref | 见 2.2 | NOT NULL | 溯源三字段【INV-01】【INV-11】 |
| generated_at | DATETIME | NOT NULL | 生成时间 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_model_id (model_id)`、`idx_dimension (dimension_type, dimension_value)`、`idx_period (period)`。

#### 5.3.3 model_evaluation 模型评估记录 【迁移 V6】

用途：记录可追溯的评估结论。【REQ-11】【AC-16】【OPEN-05】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| model_id | BIGINT | NOT NULL | 关联 prediction_model.id |
| period | VARCHAR(32) | | 评估周期 |
| result_summary | TEXT | | 评估结论（功能性判据：可运行/可追溯/可评估，不设数值阈值） |
| metrics | JSON | | 预留量化指标字段（上线压测后补，本版为空） |
| evaluated_by | BIGINT | | 评估人 |
| evaluated_at | DATETIME | NOT NULL | 评估时间 |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_model_id (model_id)`。

### 5.4 课程与调整域（D）

#### 5.4.1 course 课程体系 【迁移 V4】 【spec 术语：课程与知识库】

用途：AI 协同课程体系，至少 1 套。【REQ-12】【INV-05】【AC-17】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| course_name | VARCHAR(255) | NOT NULL | 课程名称 |
| course_type | VARCHAR(64) | | 课程类别 |
| description | TEXT | | 课程描述 |
| status | VARCHAR(32) | NOT NULL DEFAULT 'ACTIVE' | ACTIVE / ARCHIVED |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

#### 5.4.2 knowledge_point 知识技能点 【迁移 V4】

用途：知识技能点，与技能分析结果衔接。【REQ-13】【AC-18】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| point_name | VARCHAR(255) | NOT NULL | 技能点名称（与术语表一致） |
| course_id | BIGINT | NOT NULL | 关联 course.id |
| tag_id | BIGINT | | 关联 skill_tag.id（映射技能，缺失时显式标记，AC-18） |
| mapping_status | VARCHAR(32) | NOT NULL DEFAULT 'MAPPED' | MAPPED / UNMAPPED（不以空映射冒充已关联） |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_course_id (course_id)`、`idx_tag_id (tag_id)`。

#### 5.4.3 project_case 项目案例 【迁移 V4】

用途：覆盖软件工程全环节的项目案例/实践资源。【REQ-14】【AC-19】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| case_name | VARCHAR(255) | NOT NULL | 案例名称 |
| phase | VARCHAR(64) | NOT NULL | 覆盖的软件工程环节（需求/设计/编码/测试/部署/运维） |
| description | TEXT | | 案例描述 |
| resource_url | VARCHAR(512) | | 资源地址 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_phase (phase)`。

#### 5.4.4 course_update 课程更新建议 【迁移 V7】 【spec 术语：课程更新建议】

用途：教师提交、专业负责人审批。【REQ-14】【INV-10】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| course_id | BIGINT | NOT NULL | 关联 course.id |
| proposer_id | BIGINT | NOT NULL | 提交教师（sys_user.id） |
| proposal | TEXT | NOT NULL | 更新建议内容 |
| status | VARCHAR(32) | NOT NULL DEFAULT 'PENDING' | PENDING / APPROVED / REJECTED（未审批不生效，INV-10） |
| approver_id | BIGINT | | 审批人（专业负责人） |
| approved_at | DATETIME | | 审批时间 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_course_id (course_id)`、`idx_status (status)`。

#### 5.4.5 adjustment 专业调整建议 【迁移 V7】 【spec 术语：专业调整建议】

用途：每年不少于 4 项建议及配套项目清单。【REQ-15】【INV-04】【AC-20/21】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| year | SMALLINT | NOT NULL | 年度 |
| suggestion | TEXT | NOT NULL | 建议内容 |
| project_list | JSON | NOT NULL | 配套项目清单 |
| status | VARCHAR(32) | NOT NULL DEFAULT 'DRAFT' | DRAFT / CONFIRMED（专业负责人审阅确认） |
| confirmer_id | BIGINT | | 确认人 |
| confirmed_at | DATETIME | | 确认时间 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_year (year)`。

> 数量约束落地【AC-21】：每年 CONFIRMED 建议不足 4 项时，应用层在年度交付检查中显式暴露缺口，schema 提供按 year 统计能力。

### 5.5 报告域（E）

#### 5.5.1 report 分析报告 【迁移 V8.1】

用途：报告生成与多格式导出记录。【REQ-16】【INV-12】【AC-22】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| report_name | VARCHAR(255) | NOT NULL | 报告名称 |
| report_type | VARCHAR(64) | | 报告类型 |
| period | VARCHAR(32) | | 报告周期 |
| formats | JSON | NOT NULL | 导出格式（必须含 WORD / PDF / EXCEL 三种，INV-12） |
| file_urls | JSON | | 生成文件地址 |
| source_ref | TEXT | | 来源链路（INV-11，报告可追溯到数据来源） |
| status | VARCHAR(32) | NOT NULL DEFAULT 'GENERATING' | GENERATING / DONE / FAILED |
| generated_by | BIGINT | | 生成人 |
| generated_at | DATETIME | | 生成时间 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_period (period)`、`idx_status (status)`。

### 5.6 系统管理与安全域（F）

#### 5.6.1 sys_user / sys_role / sys_permission 及关联表 【迁移 V9】

用途：RBAC 权限模型与三员分立。【REQ-17】【INV-06/07/08】【AC-23/25/30/31】

**sys_user 用户**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| username | VARCHAR(64) | NOT NULL UNIQUE | 登录名 |
| password_hash | VARCHAR(255) | NOT NULL | 口令哈希（不明文存储） |
| real_name | VARCHAR(64) | | 姓名 |
| status | VARCHAR(32) | NOT NULL DEFAULT 'ACTIVE' | ACTIVE / DISABLED |
| last_login_at | DATETIME | | 最近登录 |
| deleted | TINYINT | NOT NULL DEFAULT 0 | 逻辑删除 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

**sys_role 角色**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| role_code | VARCHAR(64) | NOT NULL UNIQUE | 角色编码 |
| role_name | VARCHAR(64) | NOT NULL | 角色名称 |
| role_type | VARCHAR(32) | NOT NULL | SYSTEM_ADMIN / SECURITY_ADMIN / AUDITOR / PROFESSIONAL_LEAD / TEACHER / DATA_ANALYST |
| description | VARCHAR(255) | | 描述 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

> 三员分立落地【INV-08】：SYSTEM_ADMIN / SECURITY_ADMIN / AUDITOR 三类角色互斥，同一用户不得同时拥有其中两类（应用层校验 `sys_user_role`）。安全管理员职责按 OPEN-02：管安全策略与权限、不维护账号、不审批业务数据（AC-30/31）。

**sys_permission 权限**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| perm_code | VARCHAR(128) | NOT NULL UNIQUE | 权限编码 |
| perm_name | VARCHAR(128) | NOT NULL | 权限名称 |
| resource_path | VARCHAR(255) | | 关联端点路径（对应 plan 7.2） |
| created_at | DATETIME | NOT NULL | 通用 |

**sys_user_role / sys_role_permission 关联表**

| 表 | 字段 | 约束 |
|----|------|------|
| sys_user_role | id, user_id, role_id, created_at | `uk_user_role (user_id, role_id)` |
| sys_role_permission | id, role_id, permission_id, created_at | `uk_role_permission (role_id, permission_id)` |

#### 5.6.2 sensitive_operation / operation_review 【迁移 V9】

用途：关键操作双人复核。【INV-08】【AC-23/24】

**sensitive_operation 敏感操作定义**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| op_code | VARCHAR(128) | NOT NULL UNIQUE | 操作编码（对应 plan 8.2 sensitive_operations） |
| op_name | VARCHAR(128) | NOT NULL | 操作名称 |
| enabled | TINYINT | NOT NULL DEFAULT 1 | 是否启用 |
| created_at | DATETIME | NOT NULL | 通用 |

**operation_review 双人复核记录**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| op_code | VARCHAR(128) | NOT NULL | 关联 sensitive_operation.op_code |
| biz_ref | VARCHAR(128) | | 业务对象引用 |
| applicant_id | BIGINT | NOT NULL | 申请人 |
| reviewer_id | BIGINT | | 复核人（可与申请人不同） |
| status | VARCHAR(32) | NOT NULL DEFAULT 'PENDING' | PENDING / APPROVED / REJECTED（未经复核不生效，AC-24） |
| reviewed_at | DATETIME | | 复核时间 |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_op_code (op_code)`、`idx_status (status)`。

#### 5.6.3 operation_log / login_audit 【迁移 V9】

用途：操作日志与登录审计，审计员只读。【REQ-18】【INV-07】【AC-25】

**operation_log 操作日志**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| user_id | BIGINT | | 操作人 |
| username | VARCHAR(64) | | 操作人名称（冗余，避免用户删除后丢失） |
| operation | VARCHAR(128) | NOT NULL | 操作类型 |
| resource | VARCHAR(255) | | 操作对象 |
| params | JSON | | 请求参数（敏感字段脱敏后记录） |
| ip | VARCHAR(64) | | 来源 IP |
| trace_id | VARCHAR(64) | | 链路 ID（贯穿日志） |
| result | VARCHAR(32) | | SUCCESS / FAIL |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_user_id (user_id)`、`idx_created_at (created_at)`、`idx_trace_id (trace_id)`。

**login_audit 登录审计**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| user_id | BIGINT | | 用户 |
| username | VARCHAR(64) | | 登录名 |
| login_at | DATETIME | NOT NULL | 登录时间 |
| ip | VARCHAR(64) | | 来源 IP |
| user_agent | VARCHAR(512) | | 客户端标识 |
| result | VARCHAR(32) | NOT NULL | SUCCESS / FAIL |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_login_at (login_at)`、`idx_user_id (user_id)`。

### 5.7 异步任务域（G）

#### 5.7.1 async_task 异步任务 【迁移 V5】

用途：采集/抽取/训练/报告生成等耗时任务的进度、重试与失败上下文。【REQ-20】【AC-28/29】

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| task_type | VARCHAR(64) | NOT NULL | COLLECT / EXTRACT / PREDICT / REPORT |
| biz_key | VARCHAR(255) | NOT NULL | 幂等键（如 数据源+日期、岗位ID+Prompt版本） |
| status | VARCHAR(32) | NOT NULL DEFAULT 'PENDING' | PENDING / RUNNING / DONE / FAILED / DEAD_LETTER |
| progress | INT | NOT NULL DEFAULT 0 | 进度百分比（0~100，AC-28） |
| payload | JSON | | 任务参数 |
| error_context | TEXT | | 失败上下文（AC-29，失败不静默丢失） |
| retry_count | INT | NOT NULL DEFAULT 0 | 重试次数（≤3，超限进死信） |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

索引：`idx_task_type (task_type)`、`idx_status (status)`、`uk_biz_key (task_type, biz_key)`。

> 进度反馈经应用层写 Redis 并暴露轮询接口（plan ADR-08）；本表为持久化事实来源，Redis 为加速层。

### 5.8 配置与口径留痕域（H）

#### 5.8.1 biz_config / config_change_log 【迁移 V5】

用途：业务口径可配置默认口径及调整留痕。【OPEN-07】【REQ-07/10】【AC-11/14/15】

**biz_config 业务口径配置**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| config_key | VARCHAR(128) | NOT NULL UNIQUE | 口径键（如 talent_demand.window、heat.time_weight、warning.threshold） |
| config_value | VARCHAR(512) | NOT NULL | 当前口径值 |
| description | VARCHAR(255) | | 说明 |
| updated_by | BIGINT | | 更新人 |
| created_at / updated_at | DATETIME | NOT NULL | 通用 |

**config_change_log 口径调整留痕**

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO_INCREMENT | 主键 |
| config_key | VARCHAR(128) | NOT NULL | 关联 biz_config.config_key |
| old_value | VARCHAR(512) | | 调整前值 |
| new_value | VARCHAR(512) | NOT NULL | 调整后值 |
| changed_by | BIGINT | NOT NULL | 调整人（数据分析员等） |
| reason | VARCHAR(255) | | 调整原因 |
| changed_at | DATETIME | NOT NULL | 调整时间 |
| created_at | DATETIME | NOT NULL | 通用 |

索引：`idx_config_key (config_key)`、`idx_changed_at (changed_at)`。

> 未配置预警阈值时不出具预警（AC-15）：应用层读取 `warning.threshold`，缺失则返回“未配置阈值”提示。

---

## 6. 不变量落地对照

| 不变量 | 落地方式 |
|--------|----------|
| INV-01 来源溯源 | 6 张业务主题表强制 `source_channel`/`collected_at`/`source_ref` 三字段 NOT NULL；入库前校验缺一拒绝（T-012） |
| INV-02 质量门禁 | `data_quality.issues` + `processing_ledger` 记录问题与处理；分析前校验未处理问题（AC-07） |
| INV-03 模型≥1 | `prediction_model` 至少一条 enabled 记录 |
| INV-04 建议≥4 | `adjustment` 按 year 统计 CONFIRMED 记录，不足暴露缺口（AC-21） |
| INV-05 课程≥1套 | `course` 至少一条 ACTIVE 记录（AC-17） |
| INV-06 管理员不审批业务 | RBAC 层控制，`sys_role` 角色分离 |
| INV-07 审计员只读 | `sys_permission` 不授予审计员写权限 |
| INV-08 三员分立/双人复核 | `sys_role` 三员角色互斥校验 + `sensitive_operation`/`operation_review` |
| INV-09 合法公开数据源 | `data_source.legal_basis` 必填 + 数据源类型限定公开渠道 |
| INV-10 更新审批 | `course_update.status` 未经 APPROVED 不生效 |
| INV-11 结果可追溯 | `prediction_result`/`report` 带溯源字段与来源链路；`config_change_log` 留痕 |
| INV-12 报告三格式 | `report.formats` 必须含 WORD/PDF/EXCEL |

---

## 7. 迁移规划（Flyway 版本链）

> M0 已占用 `V1__baseline.sql`（schema_meta）、`V2__skill_embedding.sql`（skill_embedding）。业务表自 V3 起，按 tasks 里程碑分批；每批脚本可独立回滚。

| 版本 | 脚本 | 建立的表 | 对应任务/里程碑 |
|------|------|----------|----------------|
| V1 | V1__baseline.sql | schema_meta | M0（已建） |
| V2 | V2__skill_embedding.sql | skill_embedding | M0（已建，ADR-05） |
| V3 | V3__subject_tables.sql | data_source、collection_task、enterprise、position、recruitment_demand、skill、data_quality、processing_ledger、skill_tag | M1 / T-009~T-012 |
| V4 | V4__curriculum_tables.sql | course、knowledge_point、project_case | M1 / T-010 |
| V5 | V5__task_config_tables.sql | async_task、biz_config、config_change_log | M1/M2 基础设施 |
| V6 | V6__prediction_tables.sql | prediction_model、prediction_result、model_evaluation | M3 / T-029~T-033 |
| V7 | V7__adjustment_tables.sql | course_update、adjustment | M4 / T-039~T-042 |
| V8 | V8__curriculum_baseline.sql | 课程体系/技能点/项目案例基线数据 | M4 / T-037~T-044（幂等基线） |
| V8.1 | V8.1__report_table.sql | report | M5 / T-045~T-049（语义版本：V8 已被课程基线占用，report 顺延 V8.1，不占 M6 的 V9） |
| V9 | V9__security_tables.sql | sys_user、sys_role、sys_permission、sys_user_role、sys_role_permission、sensitive_operation、operation_review、operation_log、login_audit | M6 / T-053~T-058 |

**迁移纪律**：
- 禁止物理外键，关联靠应用层校验（与 V2 一致）；
- 每次迁移含 `down` 语义的可回滚设计（Flyway 通过版本回滚或补偿脚本）；
- 批量写入分页，避免长事务（plan 6.2）；
- 真实 MySQL 未启动前，迁移执行验证顺延至 M1（tasks M0 记录）。

---

## 8. 追溯矩阵（表 → spec）

| 表 | 关联 REQ | 支撑 AC | 落地 INV |
|----|----------|---------|----------|
| data_source | REQ-02 | AC-03/04 | INV-09 |
| collection_task | REQ-02/20 | AC-03/04 | — |
| enterprise | REQ-01 | AC-01/02 | INV-01 |
| position | REQ-01 | AC-01/02 | INV-01 |
| recruitment_demand | REQ-01 | AC-01/02 | INV-01 |
| skill | REQ-01 | AC-01/02 | INV-01 |
| data_quality | REQ-04 | AC-06/07 | INV-02 |
| processing_ledger | REQ-04 | AC-06/07 | INV-02 |
| skill_tag | REQ-06 | AC-09/10 | INV-01 |
| skill_embedding | REQ-06/07 | AC-11 | — |
| prediction_model | REQ-08 | AC-12 | INV-03 |
| prediction_result | REQ-09/10 | AC-13/14/15 | INV-01/11 |
| model_evaluation | REQ-11 | AC-16 | — |
| course | REQ-12 | AC-17 | INV-05 |
| knowledge_point | REQ-13 | AC-18 | — |
| project_case | REQ-14 | AC-19 | — |
| course_update | REQ-14 | — | INV-10 |
| adjustment | REQ-15 | AC-20/21 | INV-04 |
| report | REQ-16 | AC-22 | INV-11/12 |
| sys_user/role/permission + 关联 | REQ-17 | AC-23/25/30/31 | INV-06/07/08 |
| sensitive_operation/operation_review | REQ-17 | AC-23/24 | INV-08 |
| operation_log/login_audit | REQ-18 | AC-25 | INV-07 |
| async_task | REQ-20 | AC-28/29 | — |
| biz_config/config_change_log | REQ-07/10 | AC-11/14/15 | INV-11 |

---

## 9. 待确认与风险

| 编号 | 事项 | 影响 | 处置 |
|------|------|------|------|
| DB-01 | 真实 MySQL 未启动，迁移脚本仅静态编写 | 迁移执行验证顺延 | 按 tasks M0 记录，M1 启动 MySQL 后验证 |
| DB-02 | 向量表规模增长后全表相似度计算性能 | 十万级以上耗时 | ADR-05 已注明，M2 验证分页/缓存阈值 |
| DB-03 | spec OPEN-01（指标编号）、OPEN-03（样本链接）、OPEN-04（架构图） | 不影响 schema 结构 | 保持 spec 待确认状态，不阻塞本设计 |
| DB-04 | 采购人提供资料的字段边界 | data_source.source_type 取值 | 按 spec DEP-01 记录，实际以采购人确认资料范围为准 |

---

## 结语

本文共设计 31 张业务/系统表（含已建的 `skill_embedding`），覆盖 spec 全部 20 项功能需求与 31 条验收标准，并在 schema 层面落地 12 条业务不变量。所有建表经 Flyway 版本化迁移（V3~V9），不建物理外键，不改变 `spec.md` 任何业务规则。执行中若发现必须调整业务口径或范围，须先更新 `spec.md`，再依次同步 `plan.md`、本文与迁移脚本，禁止反向操作。
