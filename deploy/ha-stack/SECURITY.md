# 安全说明（deploy/ha-stack）

## 密钥清单与保管

本栈持有以下凭据，按对应方式保管：

| 凭据 | 位置 | 说明 |
|---|---|---|
| HA 长期访问令牌 | `.env` → `HAMH_HA_TOKEN` | `.env` 已被 gitignore；绝不提交 |
| MQTT 密码 | `mosquitto/config/.ha_mqtt_password` | 模式 0600，属主 1883 |
| MQTT 密码哈希 | `mosquitto/config/passwd` | 模式 0640，仅 broker 读取 |
| Matter 配对码 / PIN | Matter Hub Web UI，持久化在 `matter-hub-data/` | 视为局域网凭据 |

**绝不提交**：`.env`、`mosquitto/config/.ha_mqtt_password`、`mosquitto/config/passwd`、
`matter-hub-data/`、`ha-config/`——它们包含令牌、凭据与个人设备数据。

归档备份（`backup.sh` 产物）含密钥，模式 600，需异地单独保管；离职 / 换机时一并处置。

## 暴露面说明

- **MQTT broker 默认绑定 `127.0.0.1`**。仅在确有局域网设备接入需求时改为 `0.0.0.0`，
  并知晓：同局域网任何人都能访问 broker 端口（仍需认证）。同时修改 `mosquitto.conf`
  监听地址与 compose 端口映射。
- **Matter 桥接需要 host 网络**，在局域网内通过 mDNS 广播；同网络任何设备都可发现，
  这是 Matter 协议的固有特性。配对码 / PIN 不要外泄。
- **Home Assistant / Node-RED / Matter Hub Web UI** 在 host 网络下监听 `0.0.0.0`；
  不应对公网暴露，经反向代理接入时必须开启 HTTPS 与访问控制。
- **蓝牙能力**：Home Assistant 容器仅添加 `NET_ADMIN` / `NET_RAW` 两个 capability，
  不使用 `privileged`。

## AppArmor 处理边界

排障过程中如需卸载残留的 mosquitto 路径 profile，只禁用该遗留 profile
（属于 `apparmor` 包，不属于已安装的 mosquitto 包）；其余 AppArmor 保持启用。
判据与步骤见 `TROUBLESHOOTING.md` 第 3 节。

## 报告安全问题

请通过主仓库根目录 `SECURITY.md` 说明的渠道私下报告，不要在公开 issue / 讨论中
披露漏洞细节、令牌或内网地址。
