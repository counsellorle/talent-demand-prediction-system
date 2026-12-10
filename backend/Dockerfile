# 后端镜像（源码构建版）：由源码编译出可执行 JAR，再放进仅含 JRE 的运行镜像。
#
# 依据（均取自仓库文件，非假设）：
#   - 构建工具 Maven：pom.xml（无 mvnw / gradlew，故用 maven 基础镜像）
#   - 语言版本 Java 8：pom.xml <java.version>1.8</java.version> + maven.compiler.source/target=1.8
#   - 单模块：pom.xml 无 <modules>，packaging 为默认 jar
#   - 产物形态：spring-boot-starter-parent 2.7.18，mvn package 产出可执行 fat jar
#     （java -jar 直接启动），不是 WAR
#   - 端口 8080：与 deploy/docker-compose.yml 的 backend 服务一致
#
# 部署机若已有本地构建好的 jar，用 Dockerfile.runtime 更快（免拉 Maven 依赖）。

# ---------- 阶段 1：构建 ----------
FROM maven:3.8.8-eclipse-temurin-8 AS build
WORKDIR /app

# 依赖层缓存交给 BuildKit cache mount（/root/.m2 常驻在构建机，不写进镜像层）。
# 这里刻意不做 dependency:go-offline：本项目实测它在慢网络下要跑十几分钟，
# 而它省的只是「改代码后 mvn 重新解析依赖」的几十秒，收益远小于代价。
# pom.xml 单独 COPY 仍有意义：pom 不变时该层缓存命中，改源码不会触发重新解析。
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q -DskipTests package

# ---------- 阶段 2：运行 ----------
# temurin 是本项目 Java 8 仍在维护的发行版；openjdk 官方镜像已归档停更（拿不到安全补丁）。
FROM eclipse-temurin:8-jre-alpine

# tzdata：容器内 TZ=Asia/Shanghai 需要时区库，alpine 精简版默认不含
# libgcc：JDK 自带的 libfontmanager.so 依赖 libgcc_s.so.1，Alpine 基础镜像不含这个库。
#   缺它时 JRE 一碰 AWT 就抛 UnsatisfiedLinkError——表现为 POI 导出 Excel / 报告生成失败，
#   而启动、登录、查询全部正常，属于只在用到导出时才暴露的问题（实测 2026-12-10）。
# freetype 与 libfontconfig 由 font-wqy-zenhei 的依赖带出，不必显式声明。
# font-wqy-zenhei：报告导出 PDF 内嵌中文所需。镜像自带的 DejaVu 不含中日韩字形，
#   缺中文字体时 PdfExporter 会显式报错而不是输出乱码。装在镜像里是为了让目标机
#   不必额外准备 simhei.ttf；宿主 /opt/talent/fonts 若存在同名字体仍优先命中。
#   该包只提供 .ttc（字体集合），PdfExporter 已按扩展名分流用 TrueTypeCollection 解析。
RUN apk add --no-cache tzdata font-wqy-zenhei libgcc \
 && addgroup -S -g 10001 app \
 && adduser -S -u 10001 -G app app

WORKDIR /app

# 通配符而非写死 talent-backend-0.0.1-SNAPSHOT.jar：改版本号不用改 Dockerfile。
# Spring Boot 只产出一个 jar（*.jar.original 后缀不匹配），故通配符不会命中多文件。
COPY --from=build --chown=app:app /app/target/*.jar /app/app.jar

USER app
EXPOSE 8080

# exec 形式（非 shell 形式）：java 成为 PID 1，SIGTERM 能直达 JVM，容器可优雅停机
#
# -Djdk.tls.client.protocols=TLSv1.2 是实测得出的必要参数，不是保险起见：
#   Temurin 8u514（JDK 8 后期版本）默认启用 TLSv1.3，而 MySQL 8.0 的 TLSv1.3 实现
#   与之协商失败，表现为启动时 SQLException: SSLHandshakeException: Received fatal alert:
#   handshake_failure（同一份 jar 在旧的 openjdk:8-jre-slim 上不触发，因为其 JRE 不支持 1.3）。
#   限定客户端协议为 TLSv1.2 后连接稳定；服务端 MySQL 的 tls_version 仍保留 1.2/1.3，
#   通信仍是加密的，降级只发生在客户端协议选择这一层。
#   后续若升级 MySQL 或换 JDK 发行版，需重测并移除本参数，而不是默认留着。
ENTRYPOINT ["java", "-Djdk.tls.client.protocols=TLSv1.2", "-jar", "/app/app.jar"]
