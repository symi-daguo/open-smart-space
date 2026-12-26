## 改动说明

## 改动类型

- [ ] 新功能
- [ ] 缺陷修复
- [ ] 文档 / 重构 / 其他

## 验证

- [ ] 后端编译通过（`mvn -B -DskipTests package`）
- [ ] 前端构建通过（`pnpm build:prod`）
- [ ] 本地验证通过（`cd deploy/local && bash verify.sh`）
- [ ] 若改了数据库结构：已更新 `backend/sql/init/` 且 `verify-schema.py` 0 差异

## 合规自查

- [ ] 未引入真实品牌、真实域名/IP、个人账号或密钥
- [ ] 新增素材/依赖已在 `NOTICE` 登记许可
