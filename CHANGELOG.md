# Changelog

本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## 1.0.0 (2026-12-18)

首个正式开源版本（v1.0.0）：

- **许可证变更为 AGPL-3.0**：任何分发、修改、商用或通过网络提供本软件服务的行为，都必须以 AGPL-3.0 开源其衍生作品；上游 MIT 组件（ruoyi-vue-pro / yudao-ui-admin-vue3 / house-plan-designer）保留原 MIT 声明（见 `NOTICE`）。
- **全面脱敏**：清理上游演示账号、租户、邮箱、手机号、短信 / 邮件 / 社交登录示例密钥、示例菜单与定时任务，以及内部项目前缀（本地存储键与示例型号统一改为中性 `oss-*`）；`01-upstream.sql` 仅保留表结构、字典与基础配置，初始数据统一由 `04-seed.sql` 生成。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一为 `1.0.0`。
- **文档完善**：README 补充完整目录结构与许可说明，更新技术栈版本（Node >= 26、pnpm 12.18.0）；issue / CI 配置对齐。
- **本地验证**：JDK 25 + Spring Boot 4.1.2 后端构建、管理端与诊断 H5 生产构建、Docker Compose 本地栈（PostgreSQL 18 / Redis 8.2 / 后端 / nginx）四容器验收通过，库表与 DO 一致性校验 0 差异。

## 0.1.0 (2026-12-18)

首个开源预发布版本：

- 从内部版本拆分为无品牌默认值的独立开源项目，全新 git 历史。
- 保留自研业务板块（客户 / 产品 / 方案与 3D 演示 / 合同 / 项目 / 库存 / 采购 / 财务 / 统计 / 售后 / IoT / 知识库 / Agent / 教务 / 诊断 / 宣传 / 白标 / 组织）。
- 剥离授权不明的第三方表单系统（TDuck）与许可不完整的小程序模板；移除未启用的上游模块（mall / member / pay / bpm / report / ai / erp / wms / pms 等）。
- 后端精简为 `system / infra / saas / fms` 四个业务模块；数据库初始化整理为 4 个文件（上游基线、Quartz、业务结构、种子）。
- 上线中性品牌默认值（`智能空间平台 / 平台`），本地默认账号 `admin / admin123`。
- 新增 LICENSE、NOTICE、CONTRIBUTING、SECURITY、模块与许可审查文档、GitHub CI。