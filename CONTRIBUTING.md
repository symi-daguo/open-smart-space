# 参与贡献

感谢愿意改进 Open Smart Space！提交前请阅读以下约定。

> 本项目以 AGPL-3.0 发布：提交贡献即表示你同意以 AGPL-3.0 授权你的贡献，并确认提交内容不包含他人版权素材、商业机密或个人隐私数据。

## 开发流程

1. Fork 并创建分支：`feat/xxx`、`fix/xxx`、`docs/xxx`。
2. 本地完成修改并按 `docs/development.md` 构建、运行与自测。
3. 如涉及数据库结构：修改 `backend/sql/init/03-schema.sql` 与必要时的 `04-seed.sql`，并运行 `python3 scripts/verify-schema.py` 确认 DO 与库表一致。
4. 提交信息使用 Conventional Commits（`feat:`、`fix:`、`docs:`、`chore:` 等）。
5. 发起 Pull Request，说明改动目的、验证方式与影响范围。

## 代码约定

- 后端：Java 25 / Spring Boot 4；业务代码集中在 `backend/yudao-module-saas`，不要改上游 `yudao-module-system` / `yudao-module-infra` / `yudao-module-fms` 的公共契约；新增菜单/权限请同步种子数据。
- 前端：Vue 3 + TypeScript + Element Plus；业务页面放在 `frontend/admin/src/views/saas/`；不要引入未登记许可的字体、图片或图标。
- 品牌与合规：不要在代码或文档中写入任何真实品牌、真实业务域名/IP、个人账号或真实凭据；默认品牌以中性占位为准，由 `brand_config` 配置驱动。
- 不提交构建产物（`target/`、`dist*`）、`.env.local`、密钥与业务数据。

## 报告问题

使用 Issue 模板描述复现步骤、期望结果与实际结果；安全问题请按 `SECURITY.md` 私下报告，不要公开提交 Issue。
