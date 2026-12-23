# 构建 Vue 静态资源并随 Spring Boot 打包，运行镜像只保留 JRE 与可执行 JAR。
# 适用于没有本机 Java/Maven 的环境；需要联网拉取依赖，构建耗时取决于网络速度。
# 在仓库根目录执行：docker compose build backend
FROM node:22-alpine AS frontend-build
WORKDIR /app
RUN npm install -g pnpm@11.23.0
COPY frontend/package.json frontend/pnpm-lock.yaml frontend/pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile
COPY frontend/ ./
RUN pnpm build

FROM node:22-alpine AS public-build
WORKDIR /app
RUN npm install -g pnpm@11.23.0
COPY tablet-price-web/package.json tablet-price-web/pnpm-lock.yaml tablet-price-web/pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile
COPY tablet-price-web/ ./
RUN pnpm build

FROM maven:3.9-eclipse-temurin-21 AS build
# 构建期依赖源的镜像地址；可用 --build-arg MAVEN_MIRROR_URL=<url> 覆盖，不会带入运行镜像。
ARG MAVEN_MIRROR_URL=https://maven.aliyun.com/repository/public
WORKDIR /build
COPY backend/pom.xml ./
COPY deploy/backend/maven-settings.xml ./
# 直接打包，只解析实际构建所需依赖；缓存跨构建复用，避免 go-offline 额外下载报告插件。
COPY backend/src ./src
COPY --from=frontend-build /app/dist/ ./src/main/resources/static/
COPY --from=public-build /app/dist/ ./src/main/resources/static/public/
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -ntp -s maven-settings.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S -G app app
WORKDIR /app
COPY --from=build /build/target/*.jar /app/app.jar
USER app
ENV TZ=UTC \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -Duser.timezone=UTC -Dfile.encoding=UTF-8"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
