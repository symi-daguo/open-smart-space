# 排障详解（Troubleshooting）

按五类常见问题组织：host 网络与 mDNS、端口冲突与双引擎互抢、AppArmor 残留 profile、
目录属主与权限 EACCES、容器重启与 systemd 超时。每条给出现象、根因、修复与验证方法。

---

## 1. host 网络与 mDNS：控制器发现不到设备

### 现象

Matter 桥接已创建，但生态 App 里设备显示离线 / 无响应；`avahi-browse` 看不到
`_matter._tcp` 服务，或广播地址落在内部网卡上。

### 根因

- **Home Assistant / Node-RED / Matter Hub 必须 host 网络**：Matter 与局域网设备发现
  依赖 mDNS / SSDP / UPnP 多播，bridge 网络下控制器无法发现设备。
- **Matter Hub 的 mDNS 必须限定在局域网网卡**。未限定网卡时，它会把 `docker0` /
  `br-*` 等内部网卡地址也写进广播，控制器可能选一个它到不了的地址，表现为「设备离线」。

### 修复

1. 确认 compose 中三个服务均为 `network_mode: host`。
2. 在 `.env` 把 `MDNS_INTERFACE` 设为默认路由网卡（`ip route show default`），
   而不是 `docker0` 或网桥。
3. 重启 matter-hub：`docker compose up -d matter-hub`。

### 验证

```bash
avahi-browse -rpt _matter._tcp | grep -oE 'wlp[0-9a-z]+|wl[a-z0-9]+|enp[0-9]+|eth[0-9]+|docker0|br-[a-f0-9]+' | sort -u
# 应只出现你的局域网网卡；出现 docker0 / br-* 即泄漏
```

### 已知版本注意

部分全局 IPv6 剥离 CLI 参数只在特定上游版本可用；传入不存在的参数会让容器以
`Unknown arguments` 退出。仅在设备显示离线且网卡携带全局 IPv6 地址时再排查该参数，
`MATTER_HUB_EXTRA_ARGS` 默认留空。

---

## 2. 端口冲突与双引擎互抢

### 现象

容器反复 `Restarting (1)`，日志刷端口绑定失败；两套引擎（或两个栈实例）谁先起来谁
拿到端口，另一方无限重启。

### 根因

host 网络容器直接绑定宿主端口。本机若已有其他占用 8123 / 1880 / 8482 / 1883 /
9001 / 5540 的服务，或两个引擎版本的栈都设为开机自启，就会互抢端口。

### 修复

```bash
# 看端口占用
ss -tln | grep -E '1883|9001|8123|1880|8482|5540'

# 确认只启用一个引擎版本的 systemd unit（两者 Conflicts 互斥）
systemctl list-unit-files | grep ha-stack
```

- 不需要可选轻量引擎时，只启用 Docker 版 `ha-stack.service`。
- 同机跑第二套栈时，用 `CONTAINER_PREFIX` 区分容器名，并调整各服务端口映射。
- `compose down` 后 docker-proxy 可能还在收尾；新栈启动前等待端口释放
  （`engine.sh` 内置 `wait_ports_free`）。调试遗留的游离容器只 stop、不 remove，
  保留其数据。

### 验证

```bash
docker compose ps    # 四个容器均为 running / healthy，无反复重启
```

---

## 3. AppArmor 残留 profile：mosquitto 读不到配置（最隐蔽）

### 现象

```
Error: Unable to open config file /mosquitto/config/mosquitto.conf.
```

容器反复退出码 3，`restart: unless-stopped` 无限重试。

### 根因

宿主可能残留一个 `/etc/apparmor.d/mosquitto` 路径 profile（属于 `apparmor` 包，
mosquitto 的 apt 包被卸载后遗留）。路径 profile 会挂到**任何**可执行文件是
`/usr/sbin/mosquitto` 的进程上，包括容器里那个。

- 部分运行时给容器强制套默认 profile，覆盖掉路径 profile，该问题在其上不可见；
- 不套 profile 的运行时上，宿主 profile 直接挂到容器里的进程，容器只被允许读
  `/etc/mosquitto/*`，读不到 `/mosquitto/config/mosquitto.conf` → 退出码 3。

### 证据（内核审计日志）

```bash
dmesg | grep -i apparmor | tail
# apparmor="DENIED" operation="open" class="file" profile="mosquitto"
# name="/mosquitto/config/mosquitto.conf"
```

### 容易踩的弯路（别重复）

- **改文件权限没用**（644 / 755 / 777 都试过）：AppArmor 拒绝的是路径，不是权限位。
- **改属主也没用**：owner 匹配了照样被 LSM 拒。
- **只把 profile 文件改名成 `.disabled` 不够**：文件不再被加载，但内核里 profile
  还挂着，且 `apparmor.service` 每次开机都会按路径 hint 挂回来。

### 唯一有效的判据

```bash
grep '/usr/sbin/mosquitto' /sys/kernel/security/apparmor/profiles
# 有输出 = 还在 = 还会出事；无输出 = 已卸载
```

### 修复

两步都要做：

```bash
sudo mv /etc/apparmor.d/mosquitto /etc/apparmor.d/mosquitto.disabled
sudo apparmor_parser -R /etc/apparmor.d/mosquitto.disabled
```

若以开机自动方式执行，unit 必须排在 `apparmor.service` 之后：

```ini
[Unit]
After=apparmor.service
Requires=apparmor.service
```

### 通用排查心法

容器报 EACCES 但权限看着完全正常时：

1. **先 `dmesg | grep apparmor`**，不要猜权限；
2. 容器内 `strace` 也能定位，但需安装 strace，较慢；
3. 看到 `open() = -1 EACCES` 而 `stat` 权限没问题 → 是 LSM，不是权限。

---

## 4. 目录属主与权限 EACCES

### 现象

容器在一个明显存在的路径上报权限错误退出：

```
Error: EACCES: permission denied, lstat '/data/settings.js'
Error: Unable to open config file /mosquitto/config/mosquitto.conf.
```

### 根因

本栈把宿主机目录 bind mount 进容器。容器以固定非 root uid 运行
（mosquitto 1883、node-red 1000），无法写入属主为其他人的宿主机目录。
部分运行时容器内 root 有 CAP_DAC_OVERRIDE 可以读任意文件，该问题被掩盖；
无此能力的运行时上则直接致命。

### 修复

```bash
sudo /opt/ha-stack/scripts/fix-permissions.sh
# 只修一个:
# sudo /opt/ha-stack/scripts/fix-permissions.sh mosquitto
```

脚本把 mosquitto 三个子目录属主设为 `1883:1883`，`nodered-data` 设为 `1000:1000`；
已是目标属主则跳过，幂等。

### 验证

```bash
stat -c '%u:%g' /opt/ha-stack/mosquitto/config /opt/ha-stack/nodered-data
# 1883:1883 / 1000:1000
```

> 注意：不要把 mosquitto 的 `user: "1883:1883"` 改掉。官方镜像 entrypoint 会 chown
> 后降权运行；显式指定用户后 owner 匹配，密码文件可以保持 0600 不放宽。

---

## 5. 容器重启与 systemd 超时

### 现象

开机时容器被反复杀；systemd 报 `start-post operation timed out. Terminating.`，
或等待脚本超过 `TimeoutStartSec` 后整个 unit 失败。

### 根因

- 带等待逻辑的 `ExecStartPre` / `ExecStartPost` 耗时叠加，超过 systemd 默认
  `TimeoutStartSec`（90s）。systemd 的行为是：启动超时 → 杀掉后置脚本 → 认为
  unit 失败 → 终止主进程。
- 两个各自正确的修复可能互相打架：例如「等待某链出现」与「该链对应服务不开机自启」
  同时生效，链永远不出现，等待必然耗满超时。

### 修复

1. **缩短等待时间**：等不到就自建链，等再久也一样；把路由 / 链等待压到十几秒量级。
2. **显式设置 `TimeoutStartSec=180`**，留出余量，不依赖默认值。
3. **带失败容忍的后置动作**：`ExecStartPost=-` 前缀表示忽略失败；规则安装脚本
   始终 `exit 0`，失败只写日志，绝不拖垮引擎。

### 验证

```bash
systemctl show ha-stack-kiri.service -p NRestarts -p Result
# NRestarts=0  Result=success
```

### 教训

修 A 让 B 失效时，故障会出现在两者的交集上，而不是任何单独一个。每个修复都要配一个
「组合场景」验证——例如「链不存在 + 引擎启动」。

---

## 完整验证清单

```bash
# 1. 引擎与 unit
systemctl show ha-stack.service -p NRestarts -p Result

# 2. 容器全健康
docker ps

# 3. 功能
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8123/   # 200
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:1880/   # 200
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8482/   # 200

# 4. MQTT 认证
docker exec mosquitto sh -c \
  'mosquitto_pub -h 127.0.0.1 -u ha_user -P "$(cat /mosquitto/config/.ha_mqtt_password)" -t SYS/t -m p'

# 5. 零错误
docker logs homeassistant --tail 2000 | grep -c ' ERROR '          # 0
docker logs homeassistant --tail 2000 | grep -c 'force stop scanner'  # 0

# 6. AppArmor 已卸载
grep '/usr/sbin/mosquitto' /sys/kernel/security/apparmor/profiles   # 无输出

# 7. mDNS 只在局域网网卡
avahi-browse -rpt _matter._tcp | grep -oE 'wlp[0-9a-z]+|docker0|br-[a-f0-9]+'
# 只应出现你的局域网网卡

# 8. HA 实体完整
docker exec homeassistant python3 -c \
  "import json;print(len(json.load(open('/config/.storage/core.entity_registry'))['data']['entities']))"
```
