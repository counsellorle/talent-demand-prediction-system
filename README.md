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
目标机不需要预装 Java、Node 或 Maven —— 编译都发生在镜像构建阶段。

#### 从零跑起来

```bash
git clone <仓库地址> && cd <仓库目录>/deploy

# 1) 环境变量：样例里所有 CHANGE_ME 都必须替换，禁止把 .env 提交入库
cp .env.example .env

# 2) 宿主根目录与属主
#    先给 TALENT_HOME 赋值：.env 里的变量不会自动进入 shell，未赋值时
#    "$TALENT_HOME"/mysql 会展开成 /mysql，以 root 执行就在根目录建了一堆目录。
#    若你在 .env 里改过 TALENT_HOME，这里要同步改成同一个值。
TALENT_HOME=/opt/talent
mkdir -p "$TALENT_HOME"/mysql "$TALENT_HOME"/redis  "$TALENT_HOME"/reports \
         "$TALENT_HOME"/uploads "$TALENT_HOME"/data "$TALENT_HOME"/fonts
chown -R 10001:10001 "$TALENT_HOME"/reports "$TALENT_HOME"/uploads

# 3) 启动：镜像不存在时自动构建后端与前端
docker compose --env-file .env up -d
```

访问 `http://<部署机>/`。Flyway 在应用启动时自动建表，无需手工执行 SQL。

**最容易漏的两个必填项**（缺任何一个都表现为「后端起不来」，而报错藏在容器日志里）：

```bash
# 1) AI_LLM_GATEWAY_URL 与 AI_LLM_API_KEY 是启动必填项（@NotBlank，T-004 快速失败）。
#    没有真实密钥就填占位值 CHANGE_ME —— 系统能正常启动与登录，只是 AI 功能会失败。
#    拿到密钥后可改 .env 重启，或登录后在「AI 设置」页填写（存库，优先级更高）。

# 2) AUTH_ACCOUNTS 里的初始账号是 username:sha256(口令):ROLE 格式
#    空库首次启动靠它登录，登录后可在「账号管理」改口令并改为 PBKDF2 加盐存储
echo -n '你的口令' | sha256sum
```

**改了口令却登不上？** 种子账号只在 `sys_account` **为空**时按 `AUTH_ACCOUNTS` 导入一次，
表里已有行时改 `.env` 完全无效（旧摘要留着、新摘要进不来），表现为「改了 .env、重启了、
还是 401」。改口令必须走这三步：

```bash
# 1) 算好摘要，替换 .env 里的 AUTH_ACCOUNTS
echo -n '你的新口令' | sha256sum

# 2) 清空种子表（只清这一张，业务数据不受影响）
docker exec talent-mysql mysql -u"$(grep ^DB_USER .env | cut -d= -f2)" \
  -p"$(grep ^DB_PASSWORD .env | cut -d= -f2)" talent_db -e "TRUNCATE TABLE sys_account"

# 3) 重启后端，让种子重新导入
docker compose --env-file .env restart backend
```

`.env.example` 里给的摘要对应公开演示口令 `Init@2026`（三个账号同一口令），**仅为让你起来后能登录**，
生产环境第一步就是换掉它。

**Nacos 不再是必填项。** 后端没有引入 `spring-cloud-alibaba`（pom 无依赖、yml 无配置、
代码零引用、生产日志零条 nacos 记录），compose 里已移除 `depends_on: nacos`。
`.env.example` 给的 `NACOS_AUTH_TOKEN` 是可直接使用的公开占位串，生产替换为自己的
`openssl rand -base64 32` 即可。若确认不用注册中心，可删掉该服务回收约 480 MB 内存。

**业务数据不随仓库分发。** 起来后驾驶舱是空的，属预期行为。用 `samples/import-ok.csv`
走「数据导入」即可看到需求趋势，或在采集任务里配置 HTTP 数据源。

**初始账号只有三个管理角色，没有业务权限。** `AUTH_ACCOUNTS` 里的 sysadmin / secadmin /
auditor 对应系统管理员、安全管理员、审计员，按三员分立设计**不参与业务数据操作**——
例如系统管理员编制报告会被拒（`E403 角色[系统管理员]无权限执行[报告编制]`）。
要用业务功能，先以 sysadmin 登录，在「账号管理」里新建 `DATA_ANALYST` 等角色账号，
再用新账号做采集、导入、报告编制。


#### 服务与端口

| 服务 | 端口 | 对外 |
|---|---|---|
| nginx | 80 | ✅ 唯一对外入口 |
| backend | 8080 | ❌ 绑 `127.0.0.1` |
| mysql | 3306 | ❌ 绑 `127.0.0.1` |
| redis | 6379 | ❌ 绑 `127.0.0.1` |
| nacos | 8848 / 9848 / 9849 | ❌ 绑 `127.0.0.1` |

#### 镜像构建

通常不需要手动执行：`docker compose up -d` 在镜像不存在时会按 `build:` 字段自动构建。
下面的命令用于单独预热镜像，或在构建失败时定位问题。

前端与后端都在镜像内完成构建，目标机不需要预装 Java 或 Node：

| 镜像 | Dockerfile | 构建上下文 | 说明 |
|---|---|---|---|
| `talent-backend:1.0` | `backend/Dockerfile` | `backend/` | 多阶段：Maven 编译 → 仅 JRE 运行 |
| `talent-backend:1.0`（备选） | `backend/Dockerfile.runtime` | `backend/` | 直接装本地已编译的 jar，免拉 Maven 依赖；**要求宿主机已装 JDK 8 + Maven** |
| `talent-frontend:1.0` | `frontend/Dockerfile` | `frontend/` | 多阶段：Node 构建 → Nginx 托管静态产物 |

```bash
# 陌生人或 CI 用这条：宿主机不需要 Java/Maven，编译全在镜像里完成
cd backend && docker build -t talent-backend:1.0 .

# 只想跳过拉 Maven 依赖时才用这条（宿主机需 JDK 8 + Maven，先本地产出 jar）
cd backend && mvn -DskipTests package && docker build -f Dockerfile.runtime -t talent-backend:1.0 .

# 前端
cd frontend && docker build -t talent-frontend:1.0 .

# 前端（国内网络建议换 npm 源，见下方说明）
cd frontend && docker build --build-arg NPM_REGISTRY=https://registry.npmmirror.com/ -t talent-frontend:1.0 .
```

**前端构建卡在 `RUN npm ci` 十几分钟然后失败？** 大概率是 npm 官方源在当前网络下不可用，
不是 Dockerfile 的问题。实测症状：容器内 `npm ping` 能通（单连接正常），但 `npm ci` 的并发下载
收不到数据，300s idle 超时后整次构建失败，报 `EIDLETIMEOUT: registry.npmjs.org:443`；同一台机器
手动 `npm ci` 有时又能成功，于是很容易误判成「Docker 环境玄学」。换源可解：同一份代码用
`registry.npmmirror.com` 实测 `npm ci` 7s 完成、整镜像 26s 构建通过。

`frontend/Dockerfile` 因此暴露了 `NPM_REGISTRY` 构建参数（默认官方源，不改变默认行为），
并按 `--mount=type=cache` 缓存 `/root/.npm`，失败重试不必从零重下。该语法需要 BuildKit
（Docker 23+ 默认开启）；若有人显式设置 `DOCKER_BUILDKIT=0`，构建会直接报错而非静默降级。

`backend/Dockerfile.runtime` 要求 `backend/target/` 下存在 jar；`backend/.dockerignore` 已放行 `target/*.jar`，改版本号不需改 Dockerfile。

**目录属主（已在上面步骤 2 做过，这里是原理）**：镜像内以非 root 用户 `app`（uid/gid 10001）运行；报告与上传目录是宿主机 bind mount，必须让 10001 可写，否则导出报告与上传导入会失败——容器能正常启动，故障只在用到这两个功能时才暴露。`backend` 以非 root 落地是刻意的：即使应用被攻破，容器内进程也没有宿主机目录的写权限。

`${TALENT_HOME}/data` 为只读挂载（`:ro`），无需改属主。

#### 字体与报告导出

后端镜像内置 `font-wqy-zenhei`（文泉驿正黑），PDF 导出不依赖目标机准备字体文件：

- `REPORT_FONT_PATH` 留空 → 自动探测：先找宿主 `${TALENT_HOME}/fonts/simhei.ttf`，没有则用镜像自带的 `/usr/share/fonts/wqy-zenhei/wqy-zenhei.ttc`
- 想指定字体（例如宿主已放黑体）：在 `.env` 里写绝对路径，比自动探测优先
- 显式填了不存在的路径会**直接报错**，不会静默换字体——避免排版结果不可预期
- 该字体包是 `.ttc`（字体集合），代码按扩展名分流用 `TrueTypeCollection` 解析；`.ttf` 走原始快路径

**部署机不放源码时**：compose 里 `backend` 与 `nginx` 都同时写了 `build:` 和 `image:`，`image` 命中时不会触发构建。所以可以在一台有源码的机器上构建好，再把镜像搬过去：

```bash
docker save talent-backend:1.0 talent-frontend:1.0 | ssh <部署机> 'docker load'
```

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
