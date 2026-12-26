# 本地 HA 容器栈（deploy/ha-stack）

面向单机 / 内网演示场景的四服务容器编排层：Home Assistant、Eclipse Mosquitto、
Node-RED、home-assistant-matter-hub。与平台后端通过既有「HA 实例」录入对接，
本目录不包含后端接口代码。

> 适用：Linux 主机、Docker Engine + Compose v2、systemd。
> 不适用：直接作为生产级智能家居网关；生产部署请参考 `docs/deployment.md`。

## 架构与服务

| 服务 | 镜像（固定 tag） | 网络 | 宿主端口 | 数据卷 | 资源限制 |
|---|---|---|---|---|---|
| Home Assistant | `ghcr.io/home-assistant/home-assistant:2026.11.1` | host | 8123 | `ha-config/` | 2g / 2.0 CPU |
| Mosquitto | `eclipse-mosquitto:2.0` | bridge | `127.0.0.1:1883`、`127.0.0.1:9001` | `mosquitto/{config,data,log}/` | 128m / 0.5 CPU |
| Node-RED | `nodered/node-red:4.1.19` | host | 1880 | `nodered-data/` | 512m / 1.0 CPU |
| Matter Hub | `ghcr.io/riddix/home-assistant-matter-hub:${MATTER_HUB_VERSION:-1.7.18}` | host | 8482 | `matter-hub-data/` | 512m / 1.0 CPU |

### 关键约束（改动 compose 前必读）

1. **Home Assistant / Node-RED / Matter Hub 必须 host 网络**：Matter 与局域网设备发现
   依赖 mDNS / SSDP / UPnP 多播，bridge 网络下控制器无法发现设备。
2. **Mosquitto 使用 bridge 网络 + 端口映射**，默认只绑回环；需要局域网设备接入时，
   同时修改端口映射与 `mosquitto.conf` 监听地址。
3. **Matter Hub 的 mDNS 必须限定在局域网网卡**（`--mdns-network-interface`），
   否则会把 `docker0` / `br-*` 等内部网卡地址写进广播，控制器可能选一个到不了的地址，
   表现为「设备离线」。`MDNS_INTERFACE` 用 `ip route show default` 查询实际网卡名。
4. **Mosquitto 容器显式 `user: "1883:1883"`**；无 DAC_OVERRIDE 的运行时上，
   容器内 root 读 0600 属主 1883 的配置会 EACCES 后无限重试。

## 前置条件

- Linux（Ubuntu 22.04+ / Debian 12+ 验证口径；其他发行版需复核 AppArmor 与转发规则）
- Docker Engine 24+ 与 Compose v2（`docker compose` 子命令）
- 端口未被占用：8123 / 1880 / 8482 / 1883 / 9001 / 5540
- 首启前在 HA 界面生成长期访问令牌（个人资料 → 安全 → 长期访问令牌）

## 快速开始

```bash
# 1) 准备环境变量
cp deploy/ha-stack/.env.example deploy/ha-stack/.env
# 编辑 .env：
#   HAMH_HA_TOKEN   ← HA 长期访问令牌
#   MDNS_INTERFACE  ← 本机默认路由网卡名（ip route show default）
#   STACK_DIR       ← 栈磁盘位置（默认 /opt/ha-stack）

# 2) 装配（探测引擎、建目录、拷贝 compose/脚本、生成 MQTT 凭据、修属主）
sudo deploy/ha-stack/scripts/install.sh

# 也可以不装 systemd unit、装配完不自动启动:
#   sudo deploy/ha-stack/scripts/install.sh --no-start --no-systemd

# 3) 启动 / 查看状态
cd /opt/ha-stack
docker compose up -d
docker compose ps

# 4) 体检（只读）
deploy/ha-stack/scripts/healthcheck.sh
```

> 本目录的脚本只落文件与操作本 compose 项目，不停止、不删除其他容器；
> 不自动把令牌、密钥写入仓库。

## 服务入口

| 服务 | 地址（本机） | 说明 |
|---|---|---|
| Home Assistant | http://127.0.0.1:8123/ | 家居自动化核心 |
| Node-RED | http://127.0.0.1:1880/ | 低代码流程编排 |
| Matter Hub Web UI | http://127.0.0.1:8482/ | 桥接 Matter 生态，创建 Bridge |
| MQTT | 127.0.0.1:1883（WebSocket 9001） | 用户名见 `.env` 的 `MQTT_USER`，密码由 `setup-mqtt.sh` 生成 |

三个 Web UI 在 host 网络下监听 `0.0.0.0`，局域网可用 `http://<host-ip>:<端口>` 访问。

## 与平台后端对接

平台通过既有「IoT → HA 实例」录入本栈连接信息，无需为该栈新增后端接口：

1. 在宿主机完成本栈安装并通过 `healthcheck.sh`。
2. 平台管理端「IoT → HA 实例」新建实例：
   - **HA 地址**：`http://<宿主内网地址>:8123`
   - **访问令牌**：上一步生成的 HA 长期访问令牌
3. 保存后用实例页的「测试连接 / 健康检查」探活；令牌仅掩码展示，不回显明文。

> 说明：本栈与平台本地栈（`deploy/local/`）是两套独立 compose，端口与生命周期互不并入；
> 不要把本栈服务合并进 `compose.local.yml`。

## 备份与恢复

```bash
# 备份到 $STACK_DIR/backup/（默认保留 7 份，归档 600，含密钥需异地保管）
deploy/ha-stack/scripts/backup.sh

# 恢复
cd /opt/ha-stack && docker compose down
tar xzf backup/ha-stack-<时间戳>.tar.gz -C /opt/ha-stack
docker compose up -d
```

备份范围：`ha-config/`、`matter-hub-data/`、`nodered-data/`、`mosquitto/config/`、
compose 文件、`.env`；排除 `node_modules` 与 `mosquitto/data`。

## 脚本与 systemd 一览

| 路径 | 职责 |
|---|---|
| `scripts/install.sh` | 装配目录、拷贝文件、生成 `.env` 与 MQTT 凭据、修属主、可选安装 unit |
| `scripts/healthcheck.sh` | 只读体检：引擎、容器、HTTP、MQTT、AppArmor、mDNS、实体、日志、属主 |
| `scripts/backup.sh` | 时间戳归档备份，按份数清理旧档 |
| `scripts/engine.sh` | `status / docker / kiri` 引擎切换；可选引擎未安装时明确报错 |
| `scripts/watch.sh` | 常驻巡检，连续不健康自动回落 Docker（配合 `ha-stack-watch.service`） |
| `scripts/setup-mqtt.sh` | 生成随机 MQTT 密码、密码哈希与 broker 配置（幂等） |
| `scripts/fix-permissions.sh` | 修正 bind mount 目录属主（mosquitto 1883、node-red 1000） |
| `scripts/cleanup.sh` | 停止本栈并删除运行时数据（仅限本项目，默认保留备份，可 dry-run） |
| `systemd/ha-stack.service` | Docker 版 oneshot，`up` / `down` |
| `systemd/ha-stack-watch.service` | 巡检常驻，崩溃重启 |
| `systemd/ha-stack-kiri.service` | 可选引擎版 oneshot，停止后回落 Docker（与 Docker 版互斥） |

## 文档

- 运维手册：[`OPERATIONS.md`](OPERATIONS.md)
- 排障详解：[`TROUBLESHOOTING.md`](TROUBLESHOOTING.md)
- 安全与密钥面：[`SECURITY.md`](SECURITY.md)

## 致谢与边界

- 本目录是容器编排 / 修复层，不包含上游服务的业务代码；运行时镜像分别来自
  Home Assistant 项目、Eclipse Mosquitto 项目、Node-RED 项目与
  home-assistant-matter-hub 上游仓库，许可与署名以上游镜像 / 仓库为准。
- 编排布局参考了一个 MIT 许可的开源整合实现；版权归属与许可要点见仓库根目录
  `THIRD-PARTY-NOTICES.md` 与 `NOTICE`。
- 可选轻量引擎（`kiri` 分支）为 beta 能力；默认交付与回落目标均为 Docker。
