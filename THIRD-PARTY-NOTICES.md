# 第三方组件与许可声明（THIRD-PARTY-NOTICES）

本文件登记随仓库分发或被编排引用的第三方组件、参考实现与素材，及其许可归属。
仓库主体自有代码以 **AGPL-3.0** 发布（见根目录 `LICENSE`）；下列 MIT 组件与 AGPL-3.0
兼容，并入本项目时其 MIT 许可继续有效。上游框架、字体、素材与运行时依赖的完整登记见
根目录 [`NOTICE`](NOTICE) 与 [`docs/license-audit.md`](docs/license-audit.md)。

## 1. HA 栈编排参考实现（MIT）

- **条目**：智能家居网关容器编排整合层（compose 布局、目录结构、运维 / 排障脚本骨架）。
- **来源**：一个 MIT 许可的开源 Home Assistant 栈整合实现（只读参考，未复制品牌资产、
  文档截图、fixture、CI 配置或变更历史）。
- **版权归属**：Copyright 归该参考实现的原始作者 / 版权方所有；原始版权行与许可全文
  保存在该上游分发物中，本仓库不复刻其个人署名、仓库命名空间与个人主页链接。
- **许可要点（MIT）**：特此授予任何获得软件副本的人免费使用、复制、修改、合并、发布、
  分发、再许可与销售的权利，条件是上述版权声明与本许可声明保留在软件所有副本或实质
  部分中；软件按「现状」提供，不提供任何明示或默示担保，作者对任何索赔、损害或其他
  责任概不负责。
- **复用判定**：本目录脚本为按本仓库规范重写，结构与运维口径参考上述 MIT 实现；
  未引入其业务代码、模型、贴图、文案或测试夹具。

## 2. 运行时容器镜像（上游项目许可为准）

`deploy/ha-stack/` 编排的运行时镜像分别来自以下上游项目；镜像内的许可证、版权声明与
第三方组件以各镜像 / 上游仓库为准，本仓库不重新分发镜像二进制：

| 服务 | 上游项目 | 镜像引用 |
|---|---|---|
| Home Assistant | Home Assistant 项目 | `ghcr.io/home-assistant/home-assistant:2026.11.1` |
| Mosquitto | Eclipse Mosquitto 项目 | `eclipse-mosquitto:2.0` |
| Node-RED | Node-RED 项目（OpenJS Foundation） | `nodered/node-red:4.1.19` |
| Matter Hub | home-assistant-matter-hub 上游仓库 | `ghcr.io/riddix/home-assistant-matter-hub:1.7.18` |

## 3. 本次版本新增依赖核对（v1.0.14）

- 本版本 HA 栈编排**未新增** Maven / npm / Python 依赖；脚本仅使用系统 shell 与
  容器引擎自带客户端。
- 未打包任何第三方模型权重、贴图、字体或商业插件；运行时镜像按需拉取，不入库。
- 后续若新增可再分发组件，须先确认许可（OFL / MIT / Apache-2.0 / BSD / ISC / CC0 等），
  并在 `NOTICE` 与 `docs/license-audit.md` 登记来源与许可。

## 4. 数据组件与运行时依赖登记（v1.0.24 补充）

| 组件 | 位置 / 引入方式 | 许可 | 说明 |
|---|---|---|---|
| `org.lionsoul:ip2region` | Maven 依赖（`ip2region.xdb`，`yudao-spring-boot-starter-biz-ip` 内） | Apache-2.0 | IP 城市定位离线数据库，供登录日志等展示 IP 归属地；未修改其数据文件与代码 |
| `modood/Administrative-divisions-of-China` | 随上游 `backend/sql/init/01-upstream.sql` 的省市区字典保留 | 遵循上游仓库许可（公开数据集） | 省 / 市 / 区行政区划字典数据，随上游 MIT 框架一并保留 |
| DOMPurify（经 `vue-dompurify-html` 引入） | 前端 npm 传递依赖 | MPL-2.0（文件级弱 copyleft） | 未修改源码，仅以依赖方式使用 |
| Tinyflow 组件目录（`frontend/admin/src/components/Tinyflow/`） | **已于 v1.0.24 删除** | — | 该目录为未登记许可的第三方打包产物且全仓无引用，已整体移除，不再随仓库分发 |

> 后续若新增可再分发组件，须先确认许可并在 `NOTICE` 与 `docs/license-audit.md` 登记来源与许可。
