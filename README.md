# 产业数据库与人才需求预测系统

面向专业建设与人才培养决策的数据平台：采集产业侧的岗位需求、技能要求与企业分布，治理成可追溯的产业数据库，再据此做岗位需求预测、专业调整建议与课程体系对齐。

系统以**模块化单体**交付：一个 Spring Boot 后端（13 个模块，含公共层）+ 一个 Vue 3 前端 + 一套 Docker Compose 编排。

---

## 1. 能力范围

| 模块 | 能力 |
|---|---|
| 数据采集 | Excel/CSV 数据集导入、HTTP 数据源抓取（主机白名单）、异步采集任务、质量规则与标签校正 |
| 产业数据库 | 岗位/技能/企业/区域的标准化治理，来源溯源与口径校验 |
| 岗位需求与技能分析 | 需求趋势、技能热度、企业排行、区域分布 |
| 需求预测 | 时间序列预测与区间估计、预警阈值（环比变化率） |
| 专业调整 | 依据需求变化派生调整建议，专业负责人确认闭环 |
| 课程体系 | 培养目标/毕业要求/课程/知识点映射，变更提交与审批 |
| 报告与成果 | 报告编制、导出（Word/Excel/PDF）、归档 |
| AI 大模型 | 网关统一接入（OpenAI 兼容 / MiMo 等），密钥不出后端，用量只读可查 |
| 系统管理 | 账号、角色权限、审计日志与导出 |

需求口径见 [`spec.md`](spec.md)，技术方案见 [`plan.md`](plan.md)，任务台账见 [`tasks.md`](tasks.md)。

---

## 2. 技术栈

**后端**：Java 8 · Spring Boot 2.7.18 · MyBatis-Plus · Flyway（V1–V15 迁移）· MySQL 8 · Redis · JJWT 0.11.5 · springdoc-openapi（生产关闭）

**前端**：Vue 3.5 · TypeScript 5.6 · Vite 5 · Element Plus 2.9（按需引入）· Pinia · vue-router 4 · ECharts 5.5（按需引入）

**部署**：Docker Compose（mysql / redis / nacos / backend / nginx）· Nginx 反代 + 静态站点

### 鉴权与权限模型

- **认证**：JWT（HS256）+ 刷新令牌；外部服务端调用走 `X-API-Key`，与 JWT 并存（浏览器一律走 Bearer）
- **口令**：PBKDF2-HMAC-SHA256 加盐（迭代 600000），兼容历史 SHA-256 摘要在登录时自动升级
- **授权**：RBAC 三维（Role / Permission / DataScope），**端点策略表 + 默认拒绝**——`EndpointAccessPolicy` 未登记的端点一律拒绝，新增端点必须同时登记
- **三员分立**：系统管理员 / 安全管理员 / 审计员职责分离，互不越界；业务角色另设专业负责人、教师、数据分析员
- **登录限流**：窗口期内失败达阈值即临时锁定（多实例部署需用 Redis 存储）

---

## 3. 目录结构

```
.
├── backend/                  Spring Boot 后端（Maven）
│   └── src/main/java/com/njivt/talent/
│       ├── auth/             认证、授权、端点策略表、口令规则
│       ├── collection/       采集与导入
│       ├── analysis/         岗位需求与技能分析
│       ├── prediction/       需求预测
│       ├── curriculum/       课程体系与变更审批
│       ├── report/           报告编制与导出
│       ├── ai/               大模型网关与用量
│       ├── audit/            审计日志（内存 / JDBC 双实现）
│       ├── system/           账号与系统信息
│       └── common/           统一响应、异常映射、追踪上下文
├── frontend/                 Vue 3 前端（Vite）
│   └── src/{views,components,api,utils,router,stores,styles}
├── deploy/                   docker-compose.yml、nginx、备份
├── spec.md                   需求规格（权威业务口径）
├── plan.md                   技术方案（权威技术决策）
├── tasks.md                  任务台账与里程碑
├── db-design.md              数据库设计
├── AGENTS.md                 开发执行协议（文档裁决 / 验证 / 熔断规则）
└── session-exports/          AI 协作会话归档（脱敏）
```

---

## 4. 快速开始

### 4.1 容器化部署（推荐）

前置：Docker 20.10+（BuildKit 默认开启，后端镜像用 cache mount 缓存依赖层）、Docker Compose v2。

```bash
cd deploy
cp .env.example .env          # 填入真实值，禁止提交
docker compose --env-file .env up -d
```

| 服务 | 端口 | 对外 |
|---|---|---|
| nginx | 80 | ✅ 唯一对外入口 |
| backend | 8080 | ❌ 绑 `127.0.0.1` |
| mysql | 3306 | ❌ 绑 `127.0.0.1` |
| redis | 6379 | ❌ 绑 `127.0.0.1` |
| nacos | 8848 / 9848 / 9849 | ❌ 绑 `127.0.0.1` |

访问 `http://<部署机>/`。数据库迁移由 Flyway 在启动时自动执行，无需手工建表。

#### 镜像构建

前端与后端都在镜像内完成构建，目标机不需要预装 Java 或 Node：

| 镜像 | Dockerfile | 构建上下文 | 说明 |
|---|---|---|---|
| `talent-backend:1.0` | `backend/Dockerfile` | `backend/` | 多阶段：Maven 编译 → 仅 JRE 运行 |
| `talent-backend:1.0`（备选） | `backend/Dockerfile.runtime` | `backend/` | 直接装本地已编译的 jar，免拉 Maven 依赖 |
| `talent-frontend:1.0` | `frontend/Dockerfile` | `frontend/` | 多阶段：Node 构建 → Nginx 托管静态产物 |

```bash
# 后端（两条路选一条，产物 tag 相同）
cd backend && docker build -t talent-backend:1.0 .
cd backend && mvn -DskipTests package && docker build -f Dockerfile.runtime -t talent-backend:1.0 .

# 前端
cd frontend && docker build -t talent-frontend:1.0 .
```

`backend/Dockerfile.runtime` 要求 `backend/target/` 下存在 jar；`backend/.dockerignore` 已放行 `target/*.jar`，改版本号不需改 Dockerfile。

**部署前必做：目录属主。** 镜像内以非 root 用户 `app`（uid/gid 10001）运行；报告与上传目录是宿主机 bind mount，必须让 10001 可写，否则导出报告与上传导入会失败——容器能正常启动，故障只在用到这两个功能时才暴露：

```bash
chown -R 10001:10001 /opt/talent/reports /opt/talent/uploads
```

`/opt/talent/data` 为只读挂载（`:ro`），无需改属主。

**部署机不放源码时**：compose 的 nginx 服务带 `build.context: ../frontend`，目标机若无前端源码，用 `docker save talent-frontend:1.0 | ssh <部署机> 'docker load'` 预先导入镜像即可——`image` 已存在时 `docker compose up -d` 不会触发构建。

**TLS 说明**：后端镜像 ENTRYPOINT 固定 `-Djdk.tls.client.protocols=TLSv1.2`。Temurin 8u514 默认启用 TLS1.3，与本项目 MySQL 8.0 的 TLS1.3 实现握手失败（实测表现为启动即 `SSLHandshakeException: handshake_failure`）。通信仍加密，只是客户端协议限为 1.2；升级 MySQL 或更换 JDK 后需重测再决定是否移除。

镜像 tag 不变时 `docker compose up -d` **不会**重建容器，必须加 `--force-recreate`。

### 4.2 本地开发

**后端**（需本地 MySQL 8 与 Redis，或先把持久化设为 memory 做纯内存联调）：

```bash
cd backend
mvn spring-boot:run
```

常用环境变量（不设则用默认值）：

| 变量 | 默认 | 说明 |
|---|---|---|
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | `localhost:3306/talent_db` / 空 | 数据源 |
| `REDIS_HOST` / `REDIS_PASSWORD` | `localhost` / 空 | 刷新令牌与登录限流 |
| `APP_PERSISTENCE` | `memory` | `jdbc` 才写库，`memory` 重启即清空（仅测试用） |
| `AUTH_ACCOUNTS` | 空 | 空库时的初始账号，格式 `用户名:口令摘要:角色`，逗号分隔 |
| `JWT_SECRET` | 开发默认值 | **生产必须替换为 ≥32 字符随机串** |
| `SPRINGDOC_ENABLED` | `true` | 生产置 `false`，否则 `/v3/api-docs` 暴露全部端点 |

**前端**：

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173，/api 代理到 http://localhost:8080
```

代理目标可用 `VITE_DEV_API_TARGET=http://<host> npm run dev` 覆盖。

---

## 5. 测试与验证

```bash
cd backend && mvn test        # 291 个用例（JUnit 5 + Mockito + MockMvc）
cd frontend && npm test       # 28 个用例（权限映射 / 请求层：401 续期、错误文案）
cd frontend && npm run build  # vue-tsc 类型检查 + 生产构建
```

CI（[`.github/workflows/ci.yml`](.github/workflows/ci.yml)）在每次 push / PR 到 `main` 时校验上述三项：后端 `mvn test`、前端 `npm test`、前端 `npm run build`。

**冒烟检查点**（部署后）

| 路径 | 期望 |
|---|---|
| `/` | 200，前端入口 |
| `/health`、`/actuator/health` | 200 |
| `/v3/api-docs` | 生产 404（文档已关） |

> ⚠️ 判定某个路径是否存在**不要只看 Nginx 返回码**：`/` 的 `try_files ... /index.html` 会把不存在的路径兜底成前端页面并返回 200。要直连后端 8080 或看响应内容。

---

## 6. 账号与权限

系统**只有一个登录入口**，登录后可见的菜单与操作按钮由账号角色决定。

| 角色 | 职责 | 落地页 |
|---|---|---|
| 系统管理员 | 账号维护、AI 大模型配置 | 系统管理 |
| 安全管理员 | 角色权限、业务数据审批 | 系统管理 |
| 审计员 | 审计日志查询与导出（只读） | 系统管理 |
| 专业负责人 | 分析/预测查看、课程审批、调整建议确认、报告导出 | 驾驶舱 |
| 教师 | 分析/预测查看、课程变更提交、资源下载 | 驾驶舱 |
| 数据分析员 | 采集配置、质量管理、标签校正、报告编制与导出 | 驾驶舱 |

初始账号由 `AUTH_ACCOUNTS` 在空库时播种，落地后请立即在系统管理中改口令并删除示例账号。三员分立的账号看不到业务页面属设计行为，不是故障。

---

## 7. 安全约束

- **密钥不入库**：`deploy/.env`、`JWT_SECRET`、`API_AUTH_KEY`、大模型 API Key 只由部署机注入；`frontend/.env.example` 明确禁止把 API Key 放进 `VITE_*`（会被编进 bundle 公开）
- **端口收敛**：除 80 外所有端口绑 `127.0.0.1`，数据库不对外
- **端点默认拒绝**：新增 API 必须在 `EndpointAccessPolicy` 登记，否则一律 403
- **生产关文档**：`SPRINGDOC_ENABLED=false`
- **审计**：登录成功/失败、越权、数据变更均落审计日志（`audit_log` 表）

---

## 8. 文档索引

| 文档 | 用途 |
|---|---|
| [`AGENTS.md`](AGENTS.md) | AI/人协作的执行协议：文档裁决顺序、验证要求、熔断条件 |
| [`spec.md`](spec.md) | 需求规格：角色、业务不变量、场景、验收标准、追溯矩阵 |
| [`plan.md`](plan.md) | 技术方案：架构、数据模型、接口契约、非功能设计 |
| [`tasks.md`](tasks.md) | 任务台账：里程碑、任务状态、增量迭代记录 |
| [`db-design.md`](db-design.md) | 数据库设计说明 |
| [`demo-walkthrough.md`](demo-walkthrough.md) | 功能演示录制脚本：分镜、数据基线、录制前自检流程 |
| [`scripts/verify/`](scripts/verify) | 端到端验收脚本：接口层 `core-e2e.mjs`、浏览器层 `ui-walk.mjs` |
| [`deploy/.env.example`](deploy/.env.example) | 全部部署环境变量与取值规则 |

---

## 9. 已知限制

- 单实例设计：登录限流与刷新令牌在 Redis 未启用时为进程内存态，多实例需要 Redis（`AUTH_LOGIN_LOCK_STORE=redis`、`AUTH_REFRESH_STORE=redis`）
- AI 适配层为网关直连，未做本地模型推理
- 采集 HTTP 数据源需显式配置 `COLLECTION_ALLOWED_HOSTS`，留空即只允许文件导入
