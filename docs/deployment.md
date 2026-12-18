# 部署与运维

## 本地开发 / 验证

见 `deploy/local/README.md`。要点：

```bash
cd backend && mvn -B -DskipTests -Dmaven.test.skip=true package && cd ..
cd frontend/admin && pnpm install && pnpm build:prod && cd ../..
cd frontend/apps/diagnosis && pnpm install && pnpm build && cd ../../..
cd deploy/local && bash up.sh && bash verify.sh
```

本地默认地址与账号：`http://127.0.0.1:28081/`，`admin / admin123`。

## 生产部署检查清单

1. **数据库**：PostgreSQL 18（建议启用 pgvector 扩展），新建空库并按顺序执行 `backend/sql/init/01~04*.sql`；
   或从已有库迁移后运行 `python3 scripts/verify-schema.py` 校验一致性。
2. **配置**：基于 `backend/config/application-local.yaml.example` 生成生产配置，修改：
   数据源连接、Redis 地址与口令、`yudao.security.permit-all-urls`、租户忽略表、文件存储、第三方回调地址。
3. **密钥**：通过环境变量注入 `DB_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET`、`HA_TOKEN_KEY` 等，禁止写入仓库。
4. **后端**：JDK 25 运行 `yudao-server.jar`，按内存预算设置 `-Xms/-Xmx/-XX:MaxMetaspaceSize`；建议 2 核 4G 起步（JVM ≤ 1G）。
5. **前端**：`frontend/admin` 执行 `pnpm build:prod` 得到 `dist-prod`，`apps/diagnosis` 构建 `dist`；由 nginx 托管并对 `/admin-api/` 反向代理。
6. **HTTPS 与 nginx**：参考 `deploy/local/nginx.local.conf` 配置静态资源缓存、gzip、SPA 回退、`/diagnosis/` 与 `/promo/` 子路径；为 `/admin-api/` 开启 HTTPS。
7. **账号安全**：首次登录立即修改 `admin` 口令；为使用者创建独立账号与角色，避免共用超级管理员。
8. **备份**：每日 `pg_dump` 数据库与上传目录异地备份，定期演练恢复。
9. **监控**：关注后端 ERROR 日志、JVM 内存、磁盘占用与容器/进程存活；`scripts/verify-schema.py` 可作为升级后的回归校验。
