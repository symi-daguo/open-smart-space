# 管理端（frontend/admin）

Open Smart Space 管理后台：上游 `yudao-ui-admin-vue3`（MIT）底座 + 本项目自研业务页面（`src/views/saas/**`、`src/api/saas/**` 等，AGPL-3.0）。

- 环境要求：Node >= 26（`.nvmrc` 固定 26.13.0）、pnpm >= 12.18（`packageManager` 指定 12.18.0）。
- 开发：`pnpm install && pnpm dev`
- 生产构建：`pnpm build:prod`（输出 `dist-prod/`，由 nginx 或本仓库 `deploy/prod/` 编排挂载）
- 可选开发容器：`docker compose -f docker-compose.dev.yaml up --build`（默认 `node:26-bookworm-slim` + `pnpm@12.18.0`，仅 `127.0.0.1:5173` 暴露）
- 类型检查：`pnpm ts:check`

完整说明见仓库根目录 [`README.md`](../../README.md)、[`docs/development.md`](../../docs/development.md) 与 [`docs/deployment.md`](../../docs/deployment.md)；上游框架的文档与演示站点不适用于本仓库，已不再随包提供。