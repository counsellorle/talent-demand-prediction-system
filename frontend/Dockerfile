# 前端镜像：Node 里构建静态产物，再交给 Nginx 托管。
#
# 依据（均取自仓库文件）：
#   - 包管理器 npm：存在 package-lock.json，用 npm ci 保证可复现安装
#   - 构建命令 npm run build：package.json scripts.build = "vue-tsc --noEmit && vite build"
#     （vue-tsc 需要 devDependencies，故 npm ci 不能加 --omit=dev）
#   - 产物目录 dist：Vite 默认 outDir，且 .gitignore 已忽略 frontend/dist
#   - 部署形态：纯静态 SPA（Vue Router history 模式），不含 SSR / Node 运行时
#   - Node 版本依据：.github/workflows/ci.yml 使用 node-version 20 且构建已通过；
#     package.json 未声明 engines/.nvmrc，故此处固定 node:20-alpine 以与 CI 对齐，
#     不取 latest（避免上游大版本升级导致构建漂移）
#
# 构建（在 frontend/ 目录）：
#   docker build -t talent-frontend:1.0 .
#   # 国内网络建议换源（见下方 NPM_REGISTRY 说明）：
#   docker build --build-arg NPM_REGISTRY=https://registry.npmmirror.com/ -t talent-frontend:1.0 .
#
# Nginx 配置不放进镜像：deploy/nginx/nginx.conf 依赖 upstream backend:8080（编排内的服务名），
# 由 docker compose 以卷挂载注入，避免把编排拓扑写死进镜像。

# ---------- 阶段 1：构建 ----------
FROM node:20-alpine AS build

# npm 源。默认官方源，国内网络建议改用镜像源：
#   docker build --build-arg NPM_REGISTRY=https://registry.npmmirror.com/ -t talent-frontend:1.0 .
# 为什么需要这个开关：实测官方源在部分网络下能完成 TCP/TLS 握手却收不到数据，
# npm 会在 300s idle 超时后整次构建失败（报 EIDLETIMEOUT: registry.npmjs.org:443），
# 表现为 docker build 卡在 RUN npm ci 十几分钟；宿主机上手动 npm 却可能正常。
# 原因在出网链路，不在 Dockerfile，故保留官方源为默认值、把选择权交给构建者。
# npm 9+ 的 replace-registry-host 默认取 npmjs，会按本参数改写 lock 里的 resolved 地址，
# package-lock.json 无需为换源重生成。
ARG NPM_REGISTRY=https://registry.npmjs.org/

WORKDIR /app

# 先装依赖、后拷源码：源码改动不会导致重新 npm ci
COPY package.json package-lock.json ./
# --mount 缓存 /root/.npm：换源或网络抖动导致失败后重试，不必从零重下（需 BuildKit，
# Docker 23+ 默认开启；若显式设置 DOCKER_BUILDKIT=0，该语法不被支持，构建会直接报错）
RUN --mount=type=cache,target=/root/.npm \
    npm ci --no-audit --no-fund --registry=${NPM_REGISTRY} --fetch-retries=5

COPY . .
RUN npm run build

# ---------- 阶段 2：运行 ----------
FROM nginx:1.25-alpine AS runtime

# 只保留构建产物，源码与 node_modules 不进运行镜像
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80

# 关于非 root：Nginx 官方镜像的 master 进程需绑定 80 端口，默认以 root 启动，
# worker 进程已是 nginx 用户（见 /etc/nginx/nginx.conf 的 user nginx）。
# 若要完全非 root，需同时做两步，且两步必须一起改，否则容器起不来：
#   1) Nginx 配置 listen 80 改为 listen 8080，并加 pid /tmp/nginx.pid、临时目录指向 /tmp；
#   2) 编排端口映射改为 "80:8080"。
# 本镜像保留官方默认模型，因为 deploy/nginx/nginx.conf 与服务端口 80 已对外约定。
