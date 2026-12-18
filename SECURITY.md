# 安全策略

## 报告漏洞

请**不要**在公开 Issue 中披露安全问题。请通过仓库的 Security Advisories（私密渠道）或联系维护者提交，并尽量包含：

- 受影响版本 / 提交；
- 复现步骤或 PoC；
- 影响范围评估。

我们会在确认后尽快修复并在版本记录中致谢。

## 部署安全基线

- 首次登录后立即修改默认管理员密码（本地演示账号 `admin / admin123` 仅用于本地验证）。
- 生产环境必须替换 `JWT_SECRET`、数据库 / Redis 口令等全部密钥，不要复用 `deploy/local` 的明文开发配置。
- 仅通过 HTTPS 暴露服务；`deploy/local` 中的 PostgreSQL / Redis 端口只绑定 `127.0.0.1`，不要直接暴露公网。
- 定期备份数据库与上传文件；关注 `/admin-api/saas/plan/share/public/**`、`/admin-api/saas/screen/public/**` 等免登录接口的访问控制。
- 保持依赖为受支持的最新稳定版本。
- 对外提供服务时遵守 AGPL-3.0：向网络用户提供对应源代码与许可声明。
