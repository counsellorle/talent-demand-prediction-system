# M6 / T-060 / C-02：Java 8 后端容器构建
# 构建缓存走项目内 .cache/maven-repo（不落 C 盘由宿主 env.sh 保证；容器内用标准路径）
FROM maven:3.8.8-openjdk-8 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM openjdk:8-jre-slim
WORKDIR /app
COPY --from=build /app/target/talent-backend-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
