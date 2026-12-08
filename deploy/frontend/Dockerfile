# 前端镜像：构建阶段执行类型检查与 vite 构建，运行阶段由 nginx 提供静态资源并反代 /api。
FROM node:22-alpine AS build
WORKDIR /app
# 与本地开发一致使用 pnpm 11；依赖锁定，安装失败即中止构建。
RUN npm install -g pnpm@11.23.0
COPY frontend/package.json frontend/pnpm-lock.yaml frontend/pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile
COPY frontend/ ./
RUN pnpm build

FROM nginx:stable-alpine AS runtime
ENV TZ=UTC
COPY deploy/nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
