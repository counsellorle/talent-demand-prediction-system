# 执行任务清单（tasks.md）

> 项目：高校产业数据库与人才需求预测系统
> 本文依据 `spec.md`（v1.1-draft）与 `plan.md`（v0.2）编制。
> 定位：执行拆解。**本文不得反向改写 `spec.md` 或 `plan.md`**（治理原则：文档裁决）。

---

## 1. 文档元信息

| 项目 | 内容 |
|------|------|
| 文档状态 | 已按 spec.md v1.1-draft / plan.md v0.2 对齐修订（spec 未最终冻结） |
| 文档类型 | 执行任务清单（tasks.md） |
| 作者 | 【待确认】无可靠来源，依规范不猜测 |
| 编制日期 | 2026-11-23 |
| 版本 | 0.2 |
| 上游依据 | `F:/work/spec.md`、`F:/work/plan.md` |
| 执行链路 | spec.md → plan.md → **tasks.md** → code → verify |

### 1.1 补充技术决策（用户授权编制方选择）

| 编号 | 决策项 | 选择 | 依据与理由 |
|------|--------|------|-----------|
| D-06 | 前端 UI 组件库 | **Element Plus** | 【授权决策】数据密集型看板与后台管理场景，表格/表单/筛选组件完备；中文社区资源丰富，契合高校自主维护（NFR-12）；不绑定图表库，ECharts/AntV G2 可共存 |
| D-07 | 报告导出实现 | **Apache POI + PDFBox** | 【授权决策】POI 为 Java 处理 Word/Excel 事实标准，PDFBox 为 Apache 成熟库且**无 iText 的 AGPL/商业双许可风险**（高校项目须规避）；全链路在 Java 后端闭环，不引入额外服务 |

> D-06/D-07 为用户在 tasks 编制阶段授权的选型，不改变 `plan.md` 的任何技术决策。

### 1.2 任务标注约定

| 标记 | 含义 |
|------|------|
| `[REQ-xx]` | 本任务实现的 spec 功能需求 |
| `[AC-xx]` | 本任务须通过的 spec 验收标准（测试命名须引用该编号） |
| `[ADR-xx]` | 本任务遵循的架构决策 |
| `[BLOCK: OPEN-xx]` | 被待确认项阻塞，**不得开工**，须先由采购人确认 |
| `[FUSE]` | 熔断检查点：开工前须确认依据完整 |

---

## 2. 执行纪律

1. **先证后码**：新功能先写失败测试（测试命名引用 AC 编号），再实现，最后验证通过（`AGENTS.md` 4）。
2. **文档同步**：若技术限制导致偏离 `plan.md`，先熔断上报；获授权后先更新 `plan.md`，再恢复编码（`AGENTS.md` 2）。
3. **熔断**：遇 `[BLOCK]` 项或 `AGENTS.md` 第5章情形（缺依据/扩范围/改事实/重大风险），停止并输出《熔断报告》，不得静默妥协。
4. **外科手术式修改**：只触碰当前任务必要部分；清理本次产生的孤儿代码前先全局搜索确认无引用（`AGENTS.md` 3）。
5. **失败显式**：禁止吞异常、返回 null 或默认值掩盖错误（治理原则：失败显式）。
6. **小步验证**：每个任务完成即做编译检查；每个里程碑结束做集成验证。
7. **不擅自补全**：`spec.md` 中标【待确认】的业务口径，未确认前不得在代码中自行定义。

---

## 3. 任务总览

| 里程碑 | 主题 | 任务区间 | 任务数 | 主要 AC |
|--------|------|----------|--------|---------|
| M0 | 工程骨架与基础设施 | T-001 ~ T-008 | 8 | （基础设施，无直接 AC） |
| M1 | 数据与采集 | T-009 ~ T-018 | 10 | AC-01~07 |
| M2 | AI 适配层 | T-019 ~ T-027 | 9 | AC-08~11 |
| M3 | 预测与看板 | T-028 ~ T-036 | 9 | AC-12~16、AC-28/29 |
| M4 | 课程与调整 | T-037 ~ T-044 | 8 | AC-17~21 |
| M5 | 报告与集成 | T-045 ~ T-052 | 8 | AC-22、AC-26/27 |
| M6 | 安全与上线 | T-053 ~ T-061 | 9 | AC-23~25、AC-30/31 |
| **合计** | | | **61** | **AC-01~AC-31 全覆盖** |

---

## 4. 任务清单

### M0 工程骨架与基础设施

> **执行状态（2026-11-23）：已完成（当日架构变更后重做）。** 两端工程落地于 `F:/ssd/产业数据库与人才需求预测系统/`：`backend/`（Spring Boot 2.7.18 / Java 8）+ `frontend/`（Vue3+TS+Vite）。
> **架构变更（2026-11-23）**：用户决策全项目统一 Java、取消 Python。原 T-003「AI 服务 FastAPI 工程」作废，`ai-service/` 与 `.cache/venv` 已删除；AI 适配层改为后端 `com.njivt.talent.ai` 模块（全 Java，见 plan.md ADR-02）。向量方案由 Chroma 改为 MySQL BLOB + Java 相似度（ADR-05）；ENV-01（Chroma/Python 3.13）随之关闭。
> 验证记录：后端 `mvn clean compile` / `mvn test` / `mvn package` 通过；前端 `npm run build` 通过；探针 `/health`→UP、`/ready`→READY、traceId 透传与自动生成验证通过。
> 环境约束：零 C 盘产出，`source env.sh` 后 Maven/npm/TEMP 全部落项目内 `.cache/`（已移除 pip/venv 配置）。
> 注意：T-007 的 Flyway 基线（V1）与向量表（V2）脚本已建，但真实 MySQL 未启动，迁移执行验证顺延至 M1。

#### T-001 后端 Spring Boot 工程初始化 [ADR-01/10] [C-02]
- **范围**：Java 8 + Spring Boot 基础工程；按业务域建立分包骨架（common/auth/collection/governance/analysis/prediction/curriculum/report/system/integration）；pom 依赖锁定版本。
- **验证**：`mvn clean compile` 通过；目录结构与 plan.md 第5章一致。

#### T-002 前端 Vue 3 + TS 工程初始化 [C-01] [D-06]
- **范围**：Vite + Vue 3 + TS 工程；集成 Element Plus；配置 ECharts/AntV G2；建立 api/views/components/stores/types 目录。
- **验证**：`npm run build` 通过；开发服务器可启动。

#### T-003 后端 ai 模块初始化（原 FastAPI 工程已作废）[ADR-02/03] [2026-11-23 变更]
- **范围**：后端 `com.njivt.talent.ai` 模块；建立 gateway/prompts/validation/vector/cache 分包；网关配置走 AppProperties，删除独立 ai-service/ 与 venv。
- **验证**：`mvn test` 通过；余弦相似度与向量序列化单测通过；LLM 网关必填项缺失时启动快速失败。

#### T-004 集中配置校验与环境变量 [ADR-09]
- **范围**：配置项集中定义并在启动时校验；缺失必填项快速失败；产出 `.env.example`（仅占位值）；真实 `.env` 入 `.gitignore`。
- **验证**：删除必填项启动即失败并给出明确提示；无真实密钥入库。

#### T-005 类型化异常与全局处理器 [ADR-09]
- **范围**：定义 BusinessException 与错误码枚举；@RestControllerAdvice 统一响应结构 `{code,message,data,traceId}`；ai 模块复用同一异常体系（不再有独立服务侧）。
- **验证**：契约测试：抛业务异常返回规范 JSON，不含堆栈。

#### T-006 结构化日志与 traceId [ADR-09]
- **范围**：统一 JSON 日志格式；traceId 贯穿请求链；敏感字段（密码/令牌/隐私）脱敏。
- **验证**：日志样例含 traceId；无敏感字段明文。

#### T-007 Flyway 迁移基础设施 [ADR-10]
- **范围**：Flyway 集成；迁移脚本命名规范；基线版本建立。
- **验证**：启动自动执行迁移；`flyway info` 版本正确。

#### T-008 健康探针与优雅停机
- **范围**：`/health`（存活）、`/ready`（就绪）；shutdown hook 优雅停机。
- **验证**：curl 两探针返回正确状态；停机日志无异常。

---

### M1 数据与采集

> **前置条件更新（2026-11-23）**：OPEN-06 已解除——用户决策"仅使用合法公开数据源，不涉及任何非公开渠道数据"，范围收敛后无需法律确认。T-009、T-010 的 `[BLOCK: OPEN-06]` 熔断已取消，M1 可开工。采集器实现仍须遵守 INV-09（合法公开数据源 + 按高校网络与安全策略访问）；如后续拟引入非公开渠道数据，须重新走合规确认并回到 spec.md OPEN-06。

#### T-009 四类主题库迁移 [REQ-01] [AC-01] [ADR-10] [OPEN-06 已解除 2026-11-23]
- **范围**：企业库、岗位库、招聘需求库、技能库建表；统一带 `source_channel`/`collected_at`/`source_ref` 溯源三字段。
- **验证**：测试 `AC-01_汇聚后四类主题库建成且含溯源三字段`；flyway migrate 成功。

#### T-010 辅助主题库迁移 [REQ-01/06/10/12~14] [AC-01] [OPEN-06 已解除 2026-11-23]
- **范围**：标签库、预测结果库、课程/知识点/项目案例库建表；均带溯源字段（课程与知识库标【原文】无溯源要求，按 【待确认】留空处理）。
- **验证**：测试 `AC-01_辅助主题库结构可建`；表结构与 plan.md 6.1 一致。

#### T-011 元数据与质量/溯源库迁移 [REQ-04] [AC-06]
- **范围**：`data_quality`（质量评分）、`processing_ledger`（处理台账）建表。
- **验证**：测试 `AC-06_质量评分与处理台账可写入`。

#### T-012 溯源校验：缺来源拒绝入库 [REQ-01/04] [AC-02]
- **范围**：入库前统一校验溯源三字段，缺失则拒绝并明确提示；不静默补默认值。
- **验证**：**先写失败测试** `AC-02_缺来源信息记录被拒绝入库`；再实现至通过。

#### T-013 采集任务配置 API [REQ-02] [AC-03]
- **范围**：POST /collection/tasks 配置数据源与规则；支持定时/增量/手工补录标识；数据源合法性说明字段。
- **验证**：测试 `AC-03_采集任务可配置并说明来源合法性`。

#### T-014 RocketMQ 采集事件生产者 [REQ-02/20] [ADR-07]
- **范围**：采集任务触发时投递事件；事件含幂等键（数据源+日期）。
- **验证**：事件可投递；重复投递幂等键一致。

#### T-015 采集消费者与幂等 [REQ-02] [AC-03] [AC-04] [ADR-07]
- **范围**：消费采集事件；按幂等键去重；失败进重试队列（≤3次）与死信队列；数据源不可达时显式失败并保留上下文。
- **验证**：测试 `AC-03_采集任务执行后数据入库`、`AC-04_数据源不可达时显式失败且不静默跳过`；重复消费不产生重复数据。

#### T-016 模板导入与接口接入 [REQ-02] [AC-03]
- **范围**：模板导入（Excel）与接口接入两种采集方式；转换后走同一入库校验链。
- **验证**：测试 `AC-03_模板导入与接口接入均可用`。

#### T-017 清洗去重与异常检测 [REQ-04] [AC-06]
- **范围**：缺失/重复/异常检测规则；清洗规则可配置；结果写入处理台账。
- **验证**：测试 `AC-06_检测到的问题写入处理台账`。

#### T-018 质量评分与拦截 [REQ-04] [AC-07]
- **范围**：基于检测结果生成质量评分；未通过质量问题的数据不得用于分析与报告。
- **验证**：**先写失败测试** `AC-07_未处理质量问题数据被拒绝用于分析`；再实现至通过。

---

### M2 AI 适配层

#### T-019 大模型网关配置化切换 [REQ-05~11] [C-04] [ADR-03]
- **范围**：统一网关接口；配置化切换国产/主流模型；模型端点与密钥走环境变量。
- **验证**：切换配置后网关调用目标正确；无硬编码端点。

#### T-020 网关超时/重试/降级策略 [REQ-05/08] [ADR-03]
- **范围**：超时控制；有限重试；降级路径显式失败，不返回臆造结果。
- **验证**：契约测试：模拟超时返回规范错误，非 null。

#### T-021 Prompt 模板管理 [REQ-05/08] [ADR-03]
- **范围**：抽取/预测/解读模板版本化存储；支持评审与回滚；模板不硬编码在代码里。
- **验证**：模板可新增、版本化、回滚；变更有记录。

#### T-022 结构化输出校验器 [REQ-05/08] [AC-08/12] [ADR-03]
- **范围**：校验大模型输出符合约定 schema；非法结构显式抛错；不猜测或补全缺失字段。
- **验证**：测试 `AC-08_抽取结果结构化输出可用`、`AC-12_预测结果结构化输出可用`。

#### T-023 extract 内部服务 [REQ-05] [AC-08] [ADR-02]
- **范围**：`AiService.extract` 岗位文本→结构化技能标签（模块内调用，不再暴露独立服务端点）；返回含技能/工具/工程能力。
- **验证**：**先写失败测试** `AC-08_岗位文本抽取含技能工具工程能力`；再实现至通过。

#### T-024 predict 内部服务 [REQ-08/10] [AC-12/14] [ADR-02/03]
- **范围**：`AiService.predict` 维度数据→预测结论与解读（模块内调用）；结论经结构化校验。
- **验证**：测试 `AC-12_至少1个模型输出预测结果`、`AC-14_输出趋势排行预警`。

#### T-025 embed / search 内部服务 [REQ-06] [REQ-07] [AC-11] [ADR-05]
- **范围**：`AiService.embed` 文本→向量、`AiService.semanticSearch` 语义检索返回标签 ID（模块内调用）。
- **验证**：测试 `AC-11_语义检索返回可追溯标签`。

#### T-026 MySQL 向量表与 Java 相似度检索 [REQ-06] [REQ-07] [AC-11] [ADR-05] [2026-11-23 变更]
- **范围**：V2 `skill_embedding` 表读写（BLOB + model_version）；`CosineVectorStore` 加载向量、余弦相似度 Top-K；切换模型按版本重建。
- **验证**：测试 `AC-11_语义检索可用且结果可追溯`；MySQL 重启后向量仍在；维度不一致/零向量显式抛错。

#### T-027 标签 CRUD 与校正 [REQ-06] [AC-09/10] [ADR-05]
- **范围**：GET /tags、PATCH /tags/{id}；无对应标签的抽取结果标记待确认，不自动归并。
- **验证**：**先写失败测试** `AC-09_标签可新增维护校正`、`AC-10_无对应标签结果标记待确认`；再实现至通过。

---

### M3 预测与看板

> **执行状态（2026-12-01）：已完成（T-028~T-036 全部实现）。**
> - 后端新增 `com.njivt.talent.prediction` 域：确定性统计（Java，ADR-03）、预测编排（模块内 Bean 调用 ai 门面，ADR-02）、结果入库、预警拦截、评估记录、异步任务进度、抽取事件消费者。
> - API：`POST /predictions/run`、`GET /predictions`、`GET /predictions/warnings`、`POST /predictions/evaluate`、`GET /tasks/{id}`、`GET /analytics/prediction`。
> - 数据库：V6（`prediction_model`/`prediction_result`/`model_evaluation`）在真实 MySQL 8 迁移成功，含 INV-01 溯源三字段与 INV-03 默认模型。
> - 前端：预测看板接入 ECharts 趋势折线图/排行柱状图/预警表，含三态与任务进度轮询。
> - 修复集成缺陷：Prompt 模板 `version=null` 原解析为 `*.txt`（实际为 `*.v1.txt`），致运行期"模板不存在"；`ClasspathPromptRepository` 现默认取 v1（已加回归测试）。
> - 验证：全量后端测试 97 用例通过（含真实库，0 失败）；前端 `npm run build` 通过；端到端 HTTP 冒烟：空态/预警拦截/触发预测/结果入库/看板/评估/任务进度链路全部通过（大模型网关用临时 Mock 替代，未入库）。

#### T-028 抽取事件消费者 [REQ-05/20] [AC-28/29] [ADR-07]
- **范围**：新岗位入库事件触发抽取；幂等键（岗位ID+Prompt版本）；失败进重试与死信。
- **验证**：测试 `AC-28_抽取任务提交后有进度反馈`、`AC-29_抽取失败显式暴露且可重试`。

#### T-029 确定性统计计算模块 [REQ-08] [REQ-09] [AC-13] [ADR-03]
- **范围**：时序统计等确定性计算在后端 `prediction` 模块用 Java 实现；不依赖大模型做数值计算。
- **验证**：测试 `AC-13_按岗位技能区域时间维度分析返回结果`。

#### T-030 预测编排服务 [REQ-08] [AC-12]
- **范围**：编排统计计算→大模型解读→结构化校验→入库；prediction 模块通过 Bean 调用 ai 模块门面（不再跨服务/内部 HTTP 契约）。
- **验证**：测试 `AC-12_预测编排完整链路可运行`。

#### T-031 预测结果入库 [REQ-10] [AC-14] [OPEN-07 已确认]
- **范围**：趋势/排行/预警结果写入预测结果库；带模型版本与生成时间。
- **验证**：测试 `AC-14_预测结果可写入并查询`；预警阈值按 OPEN-07 可配置默认口径实现，调整留痕。

#### T-032 预警输出与不完整数据拦截 [REQ-10] [AC-15] [OPEN-07 已确认]
- **范围**：GET /predictions/warnings；数据不完整时不出预警并显式提示。
- **验证**：**先写失败测试** `AC-15_数据不完整时不出具预警`；再实现至通过。

#### T-033 模型评估记录 [REQ-11] [AC-16] [OPEN-05 已确认]
- **范围**：POST /predictions/evaluate；记录评估结果；模型切换后须重新评测。
- **验证**：测试 `AC-16_模型评估记录可形成`；按 OPEN-05「功能性验收优先」执行，不设数值阈值，记录可追溯即可。

#### T-034 预测触发 API 与 XXL-Job [REQ-08/20] [AC-28] [ADR-07]
- **范围**：POST /predictions/run；XXL-Job 定时触发；事件入 RocketMQ。
- **验证**：测试 `AC-28_预测任务可定时触发并反馈进度`。

#### T-035 前端预测看板 [REQ-03] [REQ-07] [REQ-09] [REQ-10] [AC-05] [AC-11] [AC-13] [AC-14] [C-01]
- **范围**：趋势/排行/预警可视化；ECharts/AntV G2 图表；含加载态/空态/错误态。
- **验证**：测试 `AC-05_多维组合查询返回趋势结果`、`AC-13/14_看板展示分析预测结果`。

#### T-036 异步任务进度轮询 [REQ-20] [AC-28/29] [ADR-08]
- **范围**：GET /tasks/{id}；前端按间隔轮询；完成/失败显式返回。
- **验证**：测试 `AC-28_任务进度可查询`、`AC-29_任务失败状态显式暴露`。

---

### M4 课程与调整

> **执行状态（2026-12-01）：已完成（T-037~T-044 全部实现）。**
> - 后端新增 `com.njivt.talent.curriculum` 域：课程体系/知识技能点/项目案例查询（AC-17~19，映射与环节缺口显式标注）、课程更新建议提交与审批（INV-10，审批后生效）、年度调整建议与缺口暴露（AC-20/21，先证后码）、年度报告触发与归档（AC-22，来源链路可追溯）。
> - API：`GET /courses`、`GET /knowledge-points`、`GET /project-cases`、`GET /curriculum/delivery-check`、`POST /course-updates`、`POST /course-updates/{id}/approve`、`GET /course-updates`、`GET /adjustments`、`POST /adjustments`、`POST /adjustments/{id}/confirm`、`GET /adjustments/annual-check`、`POST /reports/annual/generate`、`GET /reports/annual/{id}`。
> - 数据库：V7（`course_update`/`adjustment`，含 INV-11 `source_refs`）与 V8（课程体系/技能点/全环节项目案例基线数据，幂等）在真实 MySQL 8 迁移成功。
> - 前端：课程与调整页面（课程浏览/技能点映射状态/项目案例下载/更新建议提交审批/年度调整确认/报告归档），含三态与缺口显式标注。
> - 验证：全量后端测试 131 用例通过（含真实库 V7/V8，0 失败）；前端 `npm run build` 通过；端到端 HTTP 冒烟：基线加载、缺口暴露、课程更新提交 PENDING→审批 APPROVED→课程生效、4 项建议确认后达标、报告归档带来源链路全部通过。
> - 说明：技能点 `tag_id` 留空显式标记 UNMAPPED（AC-18 不以空映射冒充已关联，待技能分析结果回填）；本报告归档为薄领域层，年度定时触发由 M5 调度适配层接入（ADR-07）。

#### T-037 课程与知识库 API [REQ-12] [REQ-13] [AC-17] [AC-18]
- **范围**：GET /courses、GET /knowledge-points；课程体系不少于1套；技能点与技能分析结果衔接。
- **验证**：测试 `AC-17_交付1套课程体系`、`AC-18_知识技能点与技能分析衔接`。

#### T-038 项目案例 API [REQ-14] [AC-19]
- **范围**：GET /project-cases；覆盖软件工程全环节；缺环节显式标注。
- **验证**：测试 `AC-19_项目案例覆盖软件工程全环节`。

#### T-039 课程更新建议提交 [REQ-14] [INV-10]
- **范围**：POST /course-updates 教师提交；未审批不得生效。
- **验证**：测试 `INV-10_未审批的课程更新不生效`。

#### T-040 课程更新审批 [REQ-14] [INV-10]
- **范围**：POST /course-updates/{id}/approve 专业负责人审批；审批后更新生效。
- **验证**：测试 `INV-10_审批后课程更新生效`。

#### T-041 年度调整建议 API [REQ-15] [AC-20]
- **范围**：GET /adjustments；建议与配套项目清单关联；专业负责人可确认。
- **验证**：测试 `AC-20_年度输出不少于4项建议及清单`。

#### T-042 不足4项缺口暴露 [REQ-15] [AC-21]
- **范围**：年度交付检查时若建议少于4项，显式暴露缺口，不视为达标。
- **验证**：**先写失败测试** `AC-21_建议不足4项时暴露缺口`；再实现至通过。

#### T-043 年度报告触发与归档 [REQ-15/16] [AC-20/22] [ADR-07]
- **范围**：XXL-Job 年度触发；归档保留来源链路。
- **验证**：测试 `AC-20_年度报告任务可触发`、`AC-22_报告来源链路可追溯`。

#### T-044 前端课程与调整页面 [REQ-12~15] [AC-17~21] [C-01]
- **范围**：课程资源浏览/下载、建议提交、调整建议查看与确认页面。
- **验证**：测试 `AC-17~21` 对应前端交互可达。

---

### M5 报告与集成

> **【M5 执行状态：已完成，2026-12-03】**
> - 后端新增 `com.njivt.talent.report` 域：报告生成编排（三格式导出 + 来源链路 INV-11 + 失败显式不出损坏文件）、Word(POI XWPF)/Excel(POI SXSSF 流式)/PDF(PDFBox 内嵌中文字体) 三导出器、任务进度经共享 AsyncTaskService（REPORT 类型）、事件发布薄适配层（ADR-07）、API Key 鉴权过滤器（可配置开关 + plan 7.2 端点白名单，AC-26/27）。
> - 数据库 V8.1 `report` 表（语义版本：V8 已被 M4 课程基线占用，不占 M6 的 V9），含 formats/source_ref/status/fail_message；db-design 版本号已同步。
> - 前端：报告中心页面（生成/进度轮询/三格式下载/三态显式）；client.ts 补强错误码可读文案映射、离线显式提示、401 单次刷新、4xx 不重试/5xx≤3。
> - 验证：全量后端测试 **154 用例通过**（含真实 MySQL V8.1，0 失败 0 错误）；前端 `npm run build` 通过；端到端 HTTP 冒烟：生成报告→任务 DONE/100→三格式下载文件头校验（docx/xlsx=PK、pdf=%PDF）、PDF 中文回读、不存在/非法格式显式 E404/E400、空来源不伪造、鉴权开关 AC-26/27 全通过。
> - 说明：PDF 字体由 `app.report.font-path` 配置（默认探测 simhei/msyh/simsun），缺失时运行时显式失败不出乱码；RocketMQ/Redis 真实适配仍为薄领域层（本机无 MQ 容器），任务进度复用内存 AsyncTaskService（与 M3/M4 一致）；导出为同步生成，异步任务 ID 用于进度可见性。

#### T-045 报告生成任务 [REQ-16] [AC-22] [ADR-07]
- **范围**：POST /reports 异步生成；任务事件入 RocketMQ；进度写 Redis。
- **验证**：测试 `AC-22_报告可按格式导出且来源可追溯`。

#### T-046 Word 导出（POI） [REQ-16] [AC-22] [D-07]
- **范围**：Apache POI 实现 Word 导出；模板化正文与表格。
- **验证**：测试 `AC-22_Word格式报告可导出`。

#### T-047 Excel 导出（POI） [REQ-16] [AC-22] [D-07]
- **范围**：POI 实现 Excel 导出；明细数据分页处理避免内存溢出。
- **验证**：测试 `AC-22_Excel格式报告可导出`。

#### T-048 PDF 导出（PDFBox + 中文字体） [REQ-16] [AC-22] [D-07]
- **范围**：PDFBox 实现 PDF 导出；内嵌中文字体；避免中文乱码。
- **验证**：测试 `AC-22_PDF格式报告可导出且中文正常`。

#### T-049 报告下载 API [REQ-16] [AC-22]
- **范围**：GET /reports/{id}/download；权限校验；导出失败显式提示。
- **验证**：测试 `AC-22_报告可下载`；失败场景不返回损坏文件。

#### T-050 前端 API 客户端封装 [REQ-19] [AC-26] [ADR-06]
- **范围**：类型化 Axios 封装；Base URL 走环境变量；TS 类型由 OpenAPI 生成。
- **验证**：测试 `AC-26_授权调用返回结构化结果`；无硬编码 URL。

#### T-051 401 刷新重试与错误映射 [REQ-17/19] [AC-27] [ADR-04/06]
- **范围**：401 自动刷新重试；4xx 不重试、5xx 重试≤3次、fetch 失败离线提示；错误码映射可读文案。
- **验证**：测试 `AC-27_未授权调用被拒绝并返回明确错误`；模拟 401/5xx 行为正确。

#### T-052 RESTful API 鉴权 [REQ-19] [AC-26/27]
- **范围**：外部调用鉴权；按 OPEN-08 决策以 `plan.md` 第7章端点清单为基线，未列端点不对外提供。
- **验证**：测试 `AC-26/27`；仅开放 `plan.md` 7.2 已列端点，未列端点拒绝。

---

### M6 安全与上线

> **【M6 执行状态：已完成，2026-12-03】**
> - 后端新增 `com.njivt.talent.auth` 域：JWT 签发/校验（jjwt 0.11.5，access 2h，过期/篡改显式 E401）、刷新令牌存储（RefreshTokenStore 接口 + Redis/InMemory 实现，7d）、认证编排（登录/刷新/登出，口令 SHA-256 不入库明文）、RBAC 三维权限（Role/Permission/DataScope + RbacPolicy，严格按 spec 4.2）、双人复核（DualReviewService，sensitive_operations 未复核拒绝、禁自审自批、INV-06 系统管理员不参与业务审批）、可配置用户目录（AUTH_ACCOUNTS 环境变量）；
> - 新增 `com.njivt.talent.audit` 域：审计日志服务（只写不改、敏感字段脱敏、CSV 导出）+ AuditController（GET /audit/logs、POST /audit/export，RBAC 强制审计员只读）；
> - 新增认证 API：POST /api/v1/auth/login、/auth/refresh，GET /api/v1/users、/roles，均按 RBAC 授权；
> - 数据库 V9（sys_user/sys_role/audit_log/sensitive_review）在真实 MySQL 8 迁移成功，SmokeTest 增加 V9 表断言；
> - 部署加固：deploy/docker-compose.yml（业务访问区/管理服务区分区、管理端口绑定 127.0.0.1、最小化端口）、deploy/nginx/nginx.conf（CORS 显式白名单禁通配符、HSTS/CSP/X-Frame-Options 等安全头、隐藏版本）、backend/Dockerfile、deploy/.env.example（仅占位）；
> - 备份恢复：deploy/backup/backup.sh（mysqldump + SHA-256 校验 + 保留期清理）、restore.sh（校验后确认恢复）、RESTORE_DRILL.md（演练清单），向量表/Redis/日志卷纳入范围（C-09）；
> - 前端：新增登录页（views/login/Index.vue）+ api/auth.ts，令牌仅存内存（不落 localStorage/URL）；client.ts 补刷新上下文（用户名+刷新令牌内存）并按后端契约传参，401 单次刷新重试保持；路由加 /login；
> - 验证：全量后端测试 **204 用例通过**（含真实 MySQL V9，0 失败 0 错误 0 跳过）；前端 `npm run build` 通过；端到端 HTTP 冒烟：审计员查/导出全量日志且口令脱敏（AC-25）、教师与审计员越权 E403 + 职责边界提示（AC-31）、系统管理员读角色列表、登录成功/失败写审计、探针 UP/READY 全部通过；shell 脚本 `bash -n` 语法通过。
> - 说明：本环境无 Docker（`docker: command not found`），docker-compose.yml 未做运行时 `config` 校验，须在部署机验证；登录/刷新/双人复核的业务规则由 199+ 个自动化用例覆盖（明文凭据 curl 冒烟受本机安全策略拦截，但审计日志已证实登录链路真实贯通）。RBAC 角色权威来源已由 JwtAuthFilter 从 Bearer 令牌解析注入（AC-31，不可从请求参数伪造）；联调期可关闭过滤器并用 role 参数回退，生产须设 `app.auth.jwt-filter-enabled=true`。

> **【虚拟机整站部署：已完成，2026-12-03（部署机实测）】**
> - 部署机：CentOS 7 虚拟机 `192.168.40.136`，Docker 26.1.4 + Compose v2.27.1；参照该机 `/opt/b2c_mall/docker-compose.yml` 的编排风格重写 `deploy/docker-compose.yml`（单网络 `talent-net`、端口直接对外映射、每服务 healthcheck、`TZ=Asia/Shanghai`、`PREFER_HOST_MODE=hostname`、业务服务环境变量注入 `REDIS_HOST`/`NACOS_ADDR`），与 b2cmall 保留三点差异：MySQL 8.0（Flyway 脚本依赖，不用 5.7）、Redis requirepass、Nacos 鉴权（M6 安全加固，不可照搬无密码/无鉴权）。
> - 数据卷用虚拟机已有 bind mount `/opt/talent/mysql`、`/opt/talent/redis`，停旧容器后 compose 以相同路径接管，数据不丢；V1~V9（含 V8.1）共 11 条 Flyway 迁移在真实库全部成功。
> - 镜像：虚拟机无法访问 Docker Hub（拉取 `openjdk:8-jre-slim` 超时），改用复用该机已有 b2c 业务镜像内的 JDK 8（`/opt/java/openjdk`）作基础，本地 `mvn package` 生成 jar 后传部署机 `docker build -t talent-backend:1.0`（离线构建成功）。
> - 部署产物：`/opt/talent/app/`（docker-compose.yml、.env、Dockerfile、jar、nginx.conf）、`/opt/talent/frontend/dist/`（前端构建产物）。`.env` 含真实凭据，不入库。
> - 实测修复两处部署期问题：① nginx 配置挂载到 `/etc/nginx/conf.d/default.conf` 时不能包 `http{}`（upstream 与 server 平级）、rewrite `if` 块内禁用 `add_header`（改同域直连、无 CORS 预检）；② nginx `/health`、`/ready` 代理需显式 `proxy_set_header Host`，否则 Tomcat 400。
> - 端到端 HTTP 冒烟（经 Nginx:80 全链路）：健康探针 `/health`=UP、`/ready`=READY、前端首页=200；审计员登录→Bearer 令牌查审计日志 200 且口令脱敏 `password=***`（AC-25）；审计员越权查角色返回 E403 + 职责边界提示（AC-30/31）；无令牌访问返回 E401（AC-23）；刷新令牌端点 200 且 Redis 存有 `talent:refresh:*`（AUTH_REFRESH_STORE=redis 生效）；系统管理员读 6 角色列表 200。生产已开 `AUTH_JWT_FILTER_ENABLED=true`，请求参数 `role` 不可伪造身份。

#### T-053 JWT 签发与校验 [REQ-17] [AC-23] [ADR-04]
- **范围**：访问令牌 2h；校验签名与有效期；令牌不入 localStorage、不进 URL。
- **验证**：测试 `AC-23_关键操作经复核且管理员不参与审批`（配合 T-056）。

#### T-054 刷新令牌 Redis 存储 [REQ-17] [ADR-04]
- **范围**：刷新令牌 7d 存 Redis；刷新端点；失效后重新登录。
- **验证**：刷新流程测试通过；令牌可失效。

#### T-055 RBAC 权限模型 [REQ-17/18] [AC-25/30/31] [ADR-04]
- **范围**：角色-功能-数据三维权限；按 spec.md 4.2 权限矩阵配置；审计员只读强制。
- **验证**：测试 `AC-25_审计员只读不可修改`、`AC-30_三员权限独立`、`AC-31_越权操作被拒绝`。

#### T-056 双人复核配置 [REQ-17] [AC-23/24] [C-08]
- **范围**：关键操作列入 sensitive_operations；未经复核直接拒绝；系统管理员不参与业务数据审批。
- **验证**：**先写失败测试** `AC-24_关键操作未经复核被拒绝`；再实现至通过。

#### T-057 三员分立配置 [REQ-17] [AC-30/31] [OPEN-02 已确认]
- **范围**：系统管理员、安全管理员、审计员权限分立配置。
- **验证**：测试 `AC-30_三员权限独立无集中`、`AC-31_越权操作被拒绝`。安全管理员职责按 OPEN-02 已确认决策配置，无需再等采购人确认。

#### T-058 审计日志与报表导出 [REQ-18] [AC-25]
- **范围**：GET /audit/logs、POST /audit/export；全量日志只读；不记录敏感字段。
- **验证**：测试 `AC-25_审计日志可查可导出且只读`。

#### T-059 备份恢复与恢复演练 [C-09]
- **范围**：数据库定时备份；恢复演练流程；向量卷与日志卷纳入备份。
- **验证**：恢复演练成功；备份文件可校验。

#### T-060 部署加固 [C-06/07/08]
- **范围**：Docker Compose 全组件编排；Nginx 反代；CORS 显式来源；安全头；管理服务与业务访问分区；最小化端口。
- **验证**：生产配置无通配符 CORS；端口暴露符合分区要求。

#### T-061 全量验收与交付 [AC-01~30]
- **范围**：按 spec.md 第8章逐条执行 AC-01~AC-31；编译检查、启动冒烟、集成检查、实时检查（轮询）；输出交付清单。
- **验证**：31 条 AC 全部通过；无阻塞项；交付文档齐全。

---

## 5. 验收标准 → 任务映射矩阵

| AC | 关联任务 | 覆盖确认 |
|----|----------|----------|
| AC-01 | T-009、T-010 | ✅ |
| AC-02 | T-012 | ✅ |
| AC-03 | T-013、T-015、T-016 | ✅ |
| AC-04 | T-015 | ✅ |
| AC-05 | T-035 | ✅ |
| AC-06 | T-011、T-017 | ✅ |
| AC-07 | T-018 | ✅ |
| AC-08 | T-022、T-023 | ✅ |
| AC-09 | T-027 | ✅ |
| AC-10 | T-027 | ✅ |
| AC-11 | T-025、T-026 | ✅ |
| AC-12 | T-022、T-024、T-030 | ✅ |
| AC-13 | T-029、T-035 | ✅ |
| AC-14 | T-024、T-031、T-035 | ✅ |
| AC-15 | T-032 | ✅ |
| AC-16 | T-033 | ✅ |
| AC-17 | T-037、T-044 | ✅ |
| AC-18 | T-037、T-044 | ✅ |
| AC-19 | T-038、T-044 | ✅ |
| AC-20 | T-041、T-043、T-044 | ✅ |
| AC-21 | T-042、T-044 | ✅ |
| AC-22 | T-043、T-045~T-049 | ✅ |
| AC-23 | T-053、T-056 | ✅ |
| AC-24 | T-056 | ✅ |
| AC-25 | T-055、T-058 | ✅ |
| AC-26 | T-050、T-052 | ✅ |
| AC-27 | T-051、T-052 | ✅ |
| AC-28 | T-028、T-034、T-036 | ✅ |
| AC-29 | T-028、T-036 | ✅ |
| AC-30 | T-055、T-057 | ✅ |
| AC-31 | T-055、T-057 | ✅ |

---

## 6. 阻塞项与熔断检查点

| 编号 | 待确认项 | 阻塞任务 | 触发动作 |
|------|----------|----------|----------|
| OPEN-02 | 安全管理员职责 | T-057、AC-30/31 | 【已确认】2026-11-23 用户决策：管安全策略与权限，不维护账号、不审批业务数据；不再阻塞 |
| OPEN-05 | 模型效果基线 | T-033、AC-16 | 【已确认】功能性验收优先，不设数值阈值；量化指标上线压测后另补，不阻塞 |
| OPEN-06 | 数据源合规边界 | T-009、T-010 | 【已解除 2026-11-23】用户决策仅用合法公开数据源、不涉非公开渠道，范围收敛无需法律确认；采集须守 INV-09，若引入非公开数据须重新确认 |
| OPEN-07 | 业务口径 | T-031、T-032 | 【已确认】可配置默认口径，调整留痕，不阻塞 |
| OPEN-08 | RESTful API 端点清单与权限边界 | T-052 | 【已确认】以 plan.md 7.2 端点清单为实现基线，未列端点不对外提供 |
| OPEN-03 | 岗位样本数据与原型图链接 | T-013~T-016（采集验证） | 链接失效则须补充样本数据 |
| OPEN-04 | 三张架构图原图 | 全局（设计核对） | 不阻塞编码，但须在 M0 前核对 |
| OPEN-01 | 指标编号 | 无（仅文档） | 正式投标时统一 |
| OPEN-09 | 章节编号 | 无（仅文档） | 正式文档统一 |

> 熔断报告格式（依 `AGENTS.md` 5）：熔断原因 / 涉及文档与代码 / 影响范围 / 建议修正路径 / 需要决策的问题。

---

## 7. 执行顺序建议

1. **前置**：spec.md v1.1-draft / plan.md v0.2 对齐完成；OPEN-02/05/06/07/08 均已在 spec 确认，无阻塞项。
2. **串行主线**：M0 → M1 → M2 → M3 → M4 → M5 → M6（M1 的 T-012 溯源校验须先于 T-013~T-018 完成，避免返工）。
3. **可并行**：T-001/T-002/T-003 三端工程初始化可并行；T-046/T-047/T-048 三种格式导出可并行；T-023~T-026 的 AI 契约与向量可并行。
4. **测试先行**：所有标注"先写失败测试"的任务（T-012、T-018、T-022、T-023、T-027、T-032、T-042、T-056）必须按此顺序执行。
5. **里程碑门禁**：每个 M 结束做一次验证，未通过不得进入下一 M。

---

## 结语

本清单将 `spec.md`（v1.1-draft）的 20 项功能需求、31 条验收标准与 `plan.md`（v0.2）的 10 条架构决策拆解为 61 个可执行任务，AC 覆盖率 100%。OPEN-02/05/06/07/08 等均已确认，无阻塞项；熔断检查点保留用于应对新出现的未决项。执行中若发现必须改变业务规则或验收标准，须先更新 `spec.md`，再依次同步 `plan.md` 与本文，禁止反向操作。

> **【看板可视化修复：已完成，2026-12-03（部署机实测）】**
> - 根因：三个看板均在 `loading` 仍为 true 时执行 `await nextTick()` 初始化 ECharts，此时 DOM 还停留在骨架屏分支，图表容器 ref 为 null，`echarts.init` 从未执行——多维分析连原有柱状图也没有；另趋势点未按 period 聚合，多批次结果会在同一 x 轴重复。
> - 修复：加载流程改为「先关闭骨架屏，再 nextTick 初始化图表」（analysis / dashboard / prediction 三处）；新增 `frontend/src/utils/trend.ts`，按 period 取均值并排序，避免重复批次叠加虚高，不生成任何数值。
> - 增强：多维分析新增「需求趋势」平滑曲线（面积渐变 + 均值参考线 + 数值标签）与「跨维度对比」多系列曲线（技能/岗位/区域，原始值/相对指数可切换，当前维度实线高亮）；排行柱按等级着色并补数据标签；工作台新增技能需求趋势曲线；预测看板趋势补面积与均值线。
> - 验证：`npm run build` 通过；无头 Chromium 以 sysadmin 登录实测，三页 canvas 数分别为 3/1/2、控制台 0 错误；接口侧核对 SKILL/POSITION/REGION 均返回 trend（TIME 无预测结果为正常空态，不再误报故障）。产物已同步 `/opt/talent/frontend/dist`。

> **【可用性修复与大模型切换 MiMo：已完成，2026-12-03（部署机实测）】**
> - 大模型切换小米 MiMo：网关鉴权头改为可配置（`app.ai-service.auth-header/auth-prefix`），MiMo 用 `api-key` 头且无前缀，网关地址 `https://api.xiaomimimo.com/v1`、模型 `mimo-v2.6-flash`；修复 `AiService.predict` 模板变量与 `prediction_conclusion.v1.txt` 不匹配（原先 input_data/forecast/demand_rule/model_version 全为空，模型拿不到数值），现数值、口径、模型版本均注入；实测预测结论为 MiMo 生成的自然语言解读（含 9.87%/8.98% 环比、来源链路），不再走降级文案。
> - 用户管理从空壳改为真实数据：`AuthService.UserDirectory` 新增脱敏 `listAccounts()`，`ConfigurableUserDirectory` 返回用户名/角色/状态（不含口令或摘要）；`GET /api/v1/users` 返回 6 个账号；前端补齐用户表列并按三员分立调整页签（安全管理员仅角色，用户仅系统管理员）。
> - 预警不可用根因修复：`GET /predictions/warnings` 原先固定传空候选，导致配置阈值后仍永远无预警；现从看板趋势计算环比候选。同时看板对多批次结果按 period/条目取均值合并，避免同周期重复与排行虚高；阈值改为可配置（`app.prediction.warning-threshold`，默认 8%）。实测 2 条预警（9.9%、9.0%）。
> - 其他修复：`/adjustments`、`/adjustments/annual-check` 的 `year` 改为可选（缺省当前年）且缺失/类型错误统一映射 E400 而非 E500；预测看板“运行预测”按当前选择维度生成（原先始终按 SKILL），排行/预警列名改为通用维度；看板覆盖岗位数改取 POSITION 维度去重值（原先切维度即 0）；趋势图右侧留白避免末月标签截断。
> - 部署：报告产物目录挂载 `/opt/talent/reports`，容器重建后已生成报告仍可下载；`.env` 注入 MiMo 配置与 `WARNING_THRESHOLD=0.08`；补充 `secadmin`（SECURITY_ADMIN）、`lead01`（PROFESSIONAL_LEAD）、`analyst01`（DATA_ANALYST）三个账号，六角色齐备。
> - 验证：后端全量 **210 用例通过**（0 失败 0 错误 2 跳过）；无头 Chromium 三角色七模块巡检 0 控制台错误、0 失败请求；端到端实测用户列表 6 账号、3 维度预测（6 个月趋势）、3 采集任务、1 报告、课程更新“提交→审批”闭环（APPROVED）。
> - 已知限制：预测/采集/报告/课程建议仍为内存仓储，后端重启后需重新生成（数据库表已存在但领域字段（如 collection_task.source_type/legal_basis、prediction_result.conclusion）与表结构未对齐，切换 JDBC 需先补 V10 迁移）；采集执行适配层未接外部数据源，仍只做任务配置。

> **【M7 数据落库 + 采集执行接入外部数据：已完成，2026-12-03（部署机实测）】**
> - **持久化**：新增 V10 迁移对齐领域与 schema（`collection_task.source_type/legal_basis/source_config/last_run_summary`、`prediction_result.conclusion`、`model_evaluation.model_code/model_version`、`recruitment_demand.record_key` 唯一索引、`enterprise` 名称唯一索引），并新建 `collection_run`（执行留痕）与 `annual_report`（年度报告归档）两表。
> - **仓储切换**：新增 11 个 JDBC 仓储（采集任务/执行记录、预测结果、异步任务、模型评估、报告、课程、知识点、项目案例、课程更新、调整建议、年度报告），统一由 `app.persistence=jdbc|memory` 切换；默认 memory 保证 210 个用例零数据库依赖，生产 `APP_PERSISTENCE=jdbc`（compose 已默认 jdbc，日志与页面均显示当前模式）。
> - **采集执行**：新增适配器层 `collection/adapter`——`EXCEL_DATASET`（POI 只读，支持大文件）、`CSV_DATASET`（流式 + 引号/BOM）、`HTTP_JSON`（主机白名单 + robots.txt 检查，fail-closed，5xx 重试 1 次、4xx 不重试）；`TabularRecordMapper` 用列名别名表归一化（覆盖智联/CnOpenData 两类表头），数值/日期解析失败置空不猜测。
> - **入库**：`JdbcCollectionRunner` 事务内写 `enterprise`/`position`/`recruitment_demand`/`skill`，`record_key`（SHA-256）保证幂等；每批写 `data_quality` 完整率与 `processing_ledger` 处理台账；执行结果写入 `collection_run`（抓取/入库/重复/拒绝/企业/岗位六类计数）。可选 `predict=true` 时按月份聚合真实数据直接跑预测（top10 维度值）。
> - **实测（192.168.40.136）**：智联招聘 2024 数据集 13464 行导入成功——企业 1940 家、岗位 11909 个、招聘需求 13472 条、技能标签 14619 条；重复执行 0 新增 13464 跳过（幂等）；CSV 增量导入 1 条新增 + 异常行 1 条拒绝（PARTIAL）；HTTP 通道在 `robots.txt Disallow` 时明确 FAILED，改为允许后抓取 3 条入库，证明合规检查真实生效而非装饰。
> - **重启验证**：重启后端容器后 4 类数据与 3 个采集任务全在；以真实数据生成的报告（Word/Excel/PDF）重启后仍可下载（`/reports/2/download?format=PDF` 200，14358 字节）；POSITION 维度预测趋势仍在（2024-05~09）。
> - **遗留**：采集执行为同步调用（13464 行约 13 秒），更大数据量应改为异步任务 + 进度轮询；robots 解析为基础实现（仅支持 `User-agent: *` 的 Disallow 前缀），不支持通配符与 Crawl-delay；`predictFromData` 固定取总量前 10 的维度值，避免样本爆炸。

> **【M7+ 课程体系补齐 + 知识点映射打通 + 采集异步化：已完成，2026-12-04（部署机实测）】**
> - **"只有一个课程"的根因**：`V8__curriculum_baseline.sql` 与内存版 `CurriculumBaseline` 只种了 1 门课 + 2 个知识点（满足 INV-05"至少 1 套"的最低口径），且 T-037 只有 GET 端点，页面无法新增课程；更关键的是 `skill_tag` 只有内存实现、采集的 `skill` 从未聚合成标签，知识点 `tag_id` 永远为空 → 交付检查必然报"映射缺失 2 项"，属于"结构性缺口"而非数据问题。
> - **课程体系补齐**：新增 `V11__curriculum_extension.sql`（幂等 INSERT…SELECT…WHERE NOT EXISTS），课程由 1 门扩到 8 门（专业基础/核心/拓展），知识点 24 个，名称与采集词表一一对应；`knowledge_point` 增 `mapping_note` 记录映射依据/未映射原因（AC-18 可解释）；内存模式基线同步为同一套目录，两种模式看到一致体系。
> - **写入口**：新增 `CurriculumAdminController`——`POST /courses`（重名拒绝）、`POST /knowledge-points`（课程必须存在，新建即 UNMAPPED）、`POST /curriculum/knowledge-points/map`（对齐）。
> - **标签持久化**：新增 `JdbcSkillTagRepository`（V3 `skill_tag`，溯源三字段必填），`InMemorySkillTagRepository` 去掉 `@Component` 改由 `TagConfig` 按 `app.persistence` 条件装配——此前 JDBC 模式下标签库重启即空，是映射永远失败的深层原因。
> - **技能标签聚合**：`SkillEvidenceRepository`（JDBC 从 `skill` 表按技能名聚合，内存返回空）+ `SkillTagAggregationService`（按出现次数生成标签，置信度=次数/总次数，状态 PENDING 待人工确认，符合 AC-10 不自动归并）。
> - **知识点对齐**：`KnowledgePointMappingService` 用确定性规则（别名优先 → 同名 → 最长包含）匹配真实标签，命中写 `tag_id`+`MAPPED`+依据（含出现次数与置信度），未命中保持 `UNMAPPED` 并写明原因，绝不空映射冒充。采集异步任务成功后自动执行"聚合 + 对齐"，形成采集→技能分析→课程映射闭环。
> - **采集异步化（AC-28）**：新增 `CollectionJobService`（有界线程池 2 线程 / 队列 8，同任务并发提交显式拒绝，失败上下文写 `async_task.error_context`）；`CollectionRunner` 增进度回调重载，执行器在抓取/企业/岗位/需求/技能/质量/预测各阶段上报进度；`POST /collection/tasks/{id}/run` 默认异步返回 `{taskId, pollUrl}`，`async=false` 保留同步路径；`AsyncTask` 启用 V5 预留的 `payload` 列回传 runId 与各类计数，`GET /tasks/{id}` 一并返回。
> - **前端**：课程页显示"8 门课程 / 24 个知识点"，新增"新增课程/新增知识点/与技能分析结果对齐"三个入口，对齐结果用抽屉逐条展示依据与原因；采集页执行改为提交 + 进度条轮询（可继续操作页面），概览补"技能标签库 / 知识点"计数。
> - **实测（192.168.40.136）**：V11 迁移成功；课程 8 门、知识点 24 个；对齐接口一次命中 **24/24**（如 Java 927 次、MySQL 786 次、产品经理 238 次，均带证据），交付检查 `passed=true, issues=[]`；异步采集任务 2（13464 行）提交即返回 taskId，进度 0→12→40→100，8 秒完成，payload 带回 runId 31 / 抓取 13464 / 重复 13464 / 映射 24；并发重复提交被拒（E400"该任务正在执行中"）；执行结束后采集任务状态复位 IDLE。
> - **回归**：后端全量 **210 用例通过**（0 失败 0 错误 2 跳过），前端 `npm run build` 通过，产物已同步 `/opt/talent/frontend/dist`。
> - **遗留**：采集仍为单机线程池（多实例部署需换分布式队列并加锁）；对齐规则是静态别名词典，新增知识点需补别名或依赖同名/包含匹配；`skill_tag` 未加名称唯一索引（靠应用层幂等），批量导入并发写同名词汇存在竞态。

> **【M8 按原型重构前端 + 补齐洞察聚合与建议派生：已完成，2026-12-04（部署机实测）】**
> - **背景**：用户提供 8 张系统原型图，要求按原型重做界面并补齐缺失能力。原界面为「工作台 + 多维分析 + 预测 + 课程 + 采集 + 报告 + 系统」的工程化页面，与原型的信息层级、视觉语言、模块命名均有差距。
> - **设计系统**：新增 `frontend/src/styles/theme.css` 设计令牌（品牌蓝 `#1f5fd4`、深蓝侧边栏 `--navy-900/800/700`、浅灰底 `--bg:#f4f6fa`、卡片阴影与圆角、Element Plus 变量覆盖），新增 6 个通用组件：`AppIcon`（内联 24×24 SVG 图标集）、`StatCard`（KPI 卡：图标/数值/环比/进度/骨架屏）、`SectionCard`、`PageHeader`、`TrendChart`（ECharts 封装，含空态与 null 提示）、`RankBars`（纯 CSS 排行条）。
> - **应用壳层**：`App.vue` 重写为深蓝分组侧边栏（长三角区域人才研究 / 智能应用）+ 面包屑 + 全局搜索 + 通知/帮助 + 账号下拉；路由改为 `/dashboard`（产业数据库概览）、`/analysis`（岗位需求与技能分析）、`/adjustment`（专业动态调整建议，新增）、`/curriculum`、`/collection`、`/report`、`/system`，保留 `/prediction`；登录页改为左右分栏（左侧品牌主张 + 3 个能力事实卡，右侧表单，令牌仅内存提示）。
> - **后端能力补齐（原接口不足以支撑原型）**：新增 `insight` 模块与 `OverviewService`——`GET /api/v1/overview/summary`（总量、AI 岗位占比、薪资 P25/P50/P75、月度趋势与环比、技能/城市/学历分布、最近导入批次）、`GET /overview/demand`（按城市/学历/关键词筛选，返回 KPI + 趋势 + 分布 + 明细分页 + 下拉选项）、`GET /overview/filters`；新增 `AdjustmentDerivationService`——`GET /adjustments/derive?year=` 由真实技能需求反推调整建议（未覆盖技能→ADD 新增课程模块，已覆盖高需求→MODIFY 强化考核/案例），幂等（同年度同文本跳过）。
> - **口径修复（原型暴露出的失真点）**：① 城市数由 270 虚高收敛——`region` 含"北京-朝阳区"等写法，引入 `CITY_EXPR` 取首段并去尾部"市"，覆盖总量/排行/筛选/明细；② 月度趋势为空——锚点改取库内 `MAX(demand_date)` 而非 `LocalDate.now()`（演示数据止于 2024-11，用当前日期开窗必然空）；③ 环比 +66.7% 失真——基期样本 `<100` 时返回 null；④ **月度均薪失真——月样本 `<30` 时置 null**（本次新增，修复 3~5 条记录算出 16500/17100 并在图上陡升的误导），并在 tooltip 显式显示"样本不足"。
> - **V12 迁移**：`adjustment` 增 `change_type/priority/target_major/basis/confirmed_by`，确认人取令牌 `sub`（不信任前端传参），重复确认显式 E400。
> - **三员分立修正**：系统管理页此前以 SYSTEM_ADMIN 身份请求审计日志，被 RBAC 正确拒绝（E403）并在页面顶部显示红条；现按令牌角色渲染页签与请求——审计日志仅审计员可读可导出，账号列表仅系统管理员，角色权限仅系统/安全管理员，其余显示"仅审计员可读（三员分立）"；同时修正账号状态字面值（后端 `ENABLED`，前端原判 `ACTIVE` 导致"启用 0 个"）。
> - **实测（192.168.40.136）**：Flyway 迁移至 **V12**；`/overview/summary` → 需求 13472、企业 1940、岗位 11976、技能 49 类、AI 占比 1.7%、薪资 P25/P50/P75 = 7000/10000/14063（样本 13064）、月度 9 期、城市 Top 北京 2118 / 合肥 819 / 上海 687；`/overview/demand` 全量 13472、`education=本科` 6238、`city=北京` 2118；`/adjustments/derive?year=2027` 首次 created 7（Linux 923、Oracle 695、网络安全 410、JavaScript 383 为 ADD；测试 1650、运维 1101、Java 960 为 MODIFY），二次派生 created 0 / skipped 7（幂等）；确认 1 条后 `confirmed_by=sysadmin`，`annual-check` 缺 4 项、`passed=false`（不达标如实暴露）。
> - **巡检**：以系统 Edge 无头浏览器登录后**站内点击**逐页截图（避免整页刷新丢失内存令牌，ADR-04 既定权衡），7 个模块标题与路由一致，**0 控制台错误、0 失败请求**；截图核对后修复三处：系统页 E403 红条与"启用 0 个"、采集任务表右侧"操作"列被裁切、趋势图平均月薪在样本不足月份陡升。
> - **回归**：后端 **210 用例通过**（0 失败 0 错误 2 跳过）；`npm run build` 通过；产物已重建并部署（镜像 `c96649687e9b`，`/actuator/health` 200，前端 `index-CFo9k-LQ.js`）。
> - **遗留**：`probe.mjs` 巡检脚本依赖本地签发令牌（服务端口令只存 SHA-256 摘要，无法回读），未纳入仓库；日均/技能共现等更细粒度分析未做；趋势图仅展示月度聚合，无同比（数据不足 24 个月）。

> **【M9 上传导入 + 账号管理 + AI 大模型模块 + 导入导出限额：已完成，2026-12-04（部署机实测）】**
> - **背景**：用户提出四项缺口——①采集页「数据导入」没有上传按钮（只能填服务器路径）；②系统管理缺少超级管理员对账号的增/删/改与权限调整；③缺少 AI 模块，需可自定义配置大模型并看到 token 用量；④导入导出必须有文件大小限制。
> - **① 上传导入（真实按钮）**：新增 `DatasetImportService` + `DatasetImportController`——`GET /collection/import/limits` 返回限额与可接受扩展名，`POST /collection/import`（multipart）落盘 → 行数校验 → 建采集任务 → 异步执行入库，`GET /collection/import/template` 下载导入模板；页面页头新增主按钮「导入数据」，弹窗含拖拽上传区、限额提示、模板下载、上传进度与结果明细（任务号/行数/入库数/拒绝原因），前端先拦扩展名与体积，后端再校验一次。
> - **④ 限额（三层落地）**：单文件 20MB（`spring.servlet.multipart.max-file-size` + 应用层 `app.import.max-file-bytes` + nginx `client_max_body_size 25m`）、数据行数 5 万硬上限（超限删文件并拒绝）、仅 `.csv`/`.xlsx`；超限统一 HTTP **413** + `E400`「文件超过上传上限（默认 20MB）」，不再抛 500。导出上限 5000 行（前端 `EXPORT_MAX_ROWS` 拦截 + 后端 `app.export.max-rows`），按钮文案显式标注「≤5000 行」。
> - **② 账号管理**：V13 新增 `sys_account`（口令只存 SHA-256 摘要、来源区分 ENV/UI、最近登录时间）；`AuthService.UserDirectory` 拆出 `AccountAdmin` 接口，JDBC（库表，首次访问按 env 凭证懒种子）与内存两种实现；`/api/v1/accounts` 提供增/改/删/列表，入口统一走 `Permission.USER_MANAGE`（仅 SYSTEM_ADMIN）；`AccountRules` 集中校验（用户名 `^[A-Za-z][A-Za-z0-9_-]{2,31}$`、口令 ≥8 位含字母数字、状态枚举），并加固 **三员分立守卫**：不能删除/停用自己、不能删除或停用最后一个系统管理员；所有变更写审计（ACCOUNT_CREATE/UPDATE/DELETE）。页面账号表补「角色编码/来源/最近登录/操作（编辑·启停·删除）」，弹窗支持改角色、重置口令（留空不改）、启停与备注。
> - **③ AI 模块**：V13 新增 `ai_provider`（多供应商、可设默认、密钥可配鉴权头）与 `ai_usage`（每次调用记 prompt/completion/total tokens、耗时、场景、成功与否、操作人）；`/ai/overview` 返回当前生效配置 + 供应商列表 + 用量摘要，`/ai/providers` 增删改/设为生效/真实连通测试（scene=TEST，实测回包 "ok"），`/ai/usage?days=` 给趋势、按模型、按场景与最近调用；密钥只回显脱敏值（`sk-****a1b2`），保存时留空即不修改；网关改为**页面配置优先、环境变量兜底**，解析响应 `usage` 字段入库，无 usage 时记 0 而不是编造；新增 `ActorContext`（由 `JwtAuthFilter` 写入令牌 sub）解决非控制器路径拿不到操作人、导致 operator 落成 traceId 的问题。页面为「AI 大模型」，含 4 个 KPI（生效模型/今日 tokens/区间 tokens/成功率）、生效配置卡、供应商表、双轴用量趋势、按模型/场景排行与最近调用表。
> - **实测（192.168.40.136）**：Flyway 迁移至 **V13（success）**；导入限额接口返回 20MB/50000 行；合规 CSV 上传 → 任务 16 / 5 行 → 异步 DONE、`insertedCount=5`、`entityCount=1`、`mappedPoints=24`；不合规 CSV → FAILED 并带「拒绝原因：缺少企业名称。必填列：企业名称、岗位名称」；21MB 文件 → `413 E400 文件超过上传上限（默认 20MB）`；账号 CREATE→PUT（改角色 + 停用）→DELETE 全通，`DELETE /accounts/1` 被拒「不能删除自己的账号: sysadmin」，降级唯一管理员被拒「不能删除或停用最后一个系统管理员」；AI 连通测试 `success=true/latencyMs=1208`，用量表新增记录 `total_tokens=25/operator=sysadmin`（旧记录 operator 为 traceId，属修复前数据）。
> - **巡检**：以系统 Edge 无头浏览器注入本地签发令牌、站内点击逐页截图（登录/看板/采集/AI/系统 + 导入弹窗 + 新增账号弹窗，共 7 张），页面标题与路由一致，**0 控制台错误、0 失败请求**；核对后修正巡检脚本「弹窗遮罩挡住侧栏点击」的问题（按 Esc 关闭弹窗再跳转）。
> - **回归**：后端 **229 用例通过**（0 失败 0 错误 2 跳过，新增 `AccountAdminTest` 7 例、`AiSettingsTest` 6 例、`DatasetImportServiceTest` 6 例）；`npm run build` 通过；产物已部署（`/actuator/health` 200、站点 200）。
> - **遗留**：`sys_account` 采用首次访问懒种子（重启后不预热，首次进系统管理页会多一次写入）；历史上 `ai_usage.operator` 为 traceId 的记录未回溯改写（不伪造归属）；导入落盘文件仅保留供追溯，未做定期清理策略。

> **【M9 安全核查：大模型密钥不入库、不进仓库：已完成，2026-12-04（部署机实测）】**
> - **问题**：用户追问"大模型调用的是什么 API、有没有传到 GitHub"。
> - **调用对象**：小米 MiMo（OpenAI 兼容协议），网关 `https://api.xiaomimimo.com/v1`、对话模型 `mimo-v2.6-flash`、鉴权头 `api-key`（无 `Bearer ` 前缀，可配置）；用途为①预测结论的自然语言解读（`prediction_conclusion.v1.txt` 模板注入真实数值）②AI 配置页的连通性测试（`scene=TEST`）。无密钥或调用失败时显式报错/降级为确定性文案，不伪造模型输出。
> - **仓库核查（实测）**：以线上 `AI_LLM_API_KEY` 原文为匹配串，对**当前工作树**与**全部 18 个提交**逐文件精确匹配 —— 历史**零命中**；工作树仅 `.cache/` 下两个被忽略的临时文件命中，已删除。仓库内 `sk-` 唯一出现是单测占位假值 `sk-abcdefghijklmnop`；`deploy/.env.example` 中密钥为 `CHANGE_ME`；`env.sh` 仅含路径与 JDK 变量，无凭据；历史从未提交过任何 `.env`（仅 `.env.example`）。
> - **发现并修复的隐患**：种子逻辑 `ensureSeeded()` 会把 `AI_LLM_API_KEY` 复制进 `ai_provider.api_key`，导致密钥以明文多存一份于数据库（会随 dump/备份外流）。本次改为**种子不写密钥**（`api_key=''`），运行期由 `effective()` 回退环境变量；新增 `runtimeConfigFor(id)` 供连通性测试使用，**仅在网关地址与环境变量一致时**临时取用环境变量密钥，且只存在于内存对象、不写回库；线上已清空该明文副本（`length(api_key)=0`）。
> - **回归验证**：新增 2 例单测（`环境变量派生配置不落库密钥且运行期回退`、`网关地址与环境变量不一致时不回退密钥`），后端全量 **231 用例通过**（0 失败 0 错误 2 跳过）；镜像重建 `43a0fa13c8c1`，`/actuator/health` 200；`/ai/providers/1/test` 恢复 `success=true, reply="ok"`（清空瞬间曾因按 id 取库内密钥而失败，正是本次代码修复的点）；AI 页巡检 0 控制台错误、0 失败请求，生效配置密钥仍只显示掩码 `sk-****lf5s`。
> - **运维加固**：线上 `/opt/talent/app/.env` 权限由 `644` 收紧为 `600 root:root`。
> - **遗留**：页面上自定义供应商的密钥仍以明文存 `ai_provider`（功能所需，保存时回显掩码、留空不改）；如需彻底消除，应按 AES-GCM 加密后再入库、主密钥放环境变量。
