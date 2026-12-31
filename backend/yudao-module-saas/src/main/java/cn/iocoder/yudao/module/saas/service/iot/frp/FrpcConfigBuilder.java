/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.frp;

import cn.iocoder.yudao.module.saas.dal.dataobject.iot.FrpServerDO;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.FRP_CONFIG_GENERATE_FAILED;

/**
 * frpc 客户端配置生成器（纯函数，不碰库、不碰日志）
 *
 * 为什么两个版本都生成：
 *   现场装的 frp 版本不由我们决定 —— 老机器是 0.51，新装的是 0.6x。
 *   0.52 是一个硬分界：配置格式从 INI 换成 TOML，两种格式**互不兼容**，
 *   客户端拿错格式只会报一句语法错误。所以两个都生成，让用户按实际版本选。
 *
 * 三个刻意的约束：
 *   1. **不回显真实 token**：产出里 auth.token 一律是占位符 {{FRP_TOKEN}}，
 *      由用户自己替换成 frps 的密钥。之前这里直接回填 `server.getAuthToken()`，
 *      于是「点一下生成配置再复制」的人手里就有一份 frps 全局密钥 ——
 *      而这个页面是给装维人员用的，不是只有运维能进；
 *   2. **local_ip / local_port 由内网地址解析**，不让用户手填 ——
 *      手填必然出现「IP 打错一位」「端口 8123 写成 8124」这种查半天的故障；
 *   3. **代理名 slug 化**：frp 的 proxy name 只认 [a-z0-9-]，
 *      中文实例名（「总部 HA」）直接塞进去 frps 会拒连，
 *      过滤到空就用 instanceId 兜底，保证同一服务端上不重名。
 */
public final class FrpcConfigBuilder {

    public static final String FORMAT_TOML = "toml";
    public static final String FORMAT_INI = "ini";

    /**
     * 配置里的 token 占位符
     *
     * 实例页和 frp 组网页都产出这个占位符，口径只留一个地方：
     * 两处各写一份必然漂移（之前就是这样：实例页占位符、组网页真值）。
     */
    public static final String TOKEN_PLACEHOLDER = "{{FRP_TOKEN}}";

    /** HA 默认端口：内网地址里没写端口时用它 */
    private static final int DEFAULT_HA_PORT = 8123;

    /** 代理名里 slug 段的长度上限，留点余量给 "ha-" 前缀和 id 后缀 */
    private static final int SLUG_MAX_LENGTH = 32;

    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private FrpcConfigBuilder() {
    }

    // ==================== 对外入口 ====================

    /** 按格式生成配置文本；format 为空或缺省时按 TOML（新装版本占多数） */
    public static String build(String format, FrpServerDO server, Long instanceId, String instanceName,
                               String localUrl, Integer remotePort) {
        return build(format, server, instanceId, instanceName, localUrl, remotePort, LocalDateTime.now());
    }

    /**
     * 同上，但显式传入生成时间 —— 便于单测断言（否则时间戳每次都不同）
     */
    public static String build(String format, FrpServerDO server, Long instanceId, String instanceName,
                               String localUrl, Integer remotePort, LocalDateTime generatedAt) {
        LocalTarget local = parseLocalUrl(localUrl);
        String proxyName = proxyName(instanceName, instanceId);
        return isToml(format)
                ? buildToml(server, instanceName, proxyName, local, remotePort, generatedAt)
                : buildIni(server, instanceName, proxyName, local, remotePort, generatedAt);
    }

    public static String filename(String format, Long instanceId) {
        String ext = isToml(format) ? FORMAT_TOML : FORMAT_INI;
        return "frpc-ha-" + instanceId + "." + ext;
    }

    public static boolean isToml(String format) {
        return format == null || format.isBlank()
                || !FORMAT_INI.equalsIgnoreCase(format.trim());
    }

    /** 格式归一化成 toml / ini，供 VO 回显 */
    public static String normalizeFormat(String format) {
        return isToml(format) ? FORMAT_TOML : FORMAT_INI;
    }

    /**
     * 代理名：ha-{实例名slug}-{instanceId}
     *
     * slug 里只留 [a-z0-9-]：中文、空格、下划线、点号全部当成分隔符处理，
     * 连续分隔符压成一个。过滤完是空串（实例名纯中文）就只留 ha-{id}，
     * 避免生成 "ha--1024" 这种看着像拼错的名字。
     */
    public static String proxyName(String instanceName, Long instanceId) {
        String slug = slugify(instanceName);
        return slug.isEmpty() ? "ha-" + instanceId : "ha-" + slug + "-" + instanceId;
    }

    /**
     * 从 HA 内网地址解析 host / port
     *
     * 容错三种写法：http://192.0.2.10:8123、https://ha.local、192.0.2.10:8123。
     * 解析不出来抛 FRP_CONFIG_GENERATE_FAILED，并**在消息里带上原始地址** ——
     * 用户填错时最想知道的就是「我填的这串到底哪儿不对」。
     */
    public static LocalTarget parseLocalUrl(String url) {
        String raw = url == null ? "" : url.trim();
        if (raw.isEmpty()) {
            throw exception(FRP_CONFIG_GENERATE_FAILED, "实例没有填写内网地址（local_url / base_url 都为空）");
        }
        // 不带协议头时 URI 会把 "192.0.2.10" 当成 scheme，补一个 http:// 最稳
        String normalized = raw.contains("://") ? raw : "http://" + raw;
        try {
            URI uri = URI.create(normalized);
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                throw exception(FRP_CONFIG_GENERATE_FAILED,
                        "内网地址「" + raw + "」解析不出主机，期望形如 http://192.0.2.10:8123");
            }
            int port = uri.getPort() > 0 ? uri.getPort() : DEFAULT_HA_PORT;
            return new LocalTarget(host, port);
        } catch (IllegalArgumentException e) {
            throw exception(FRP_CONFIG_GENERATE_FAILED,
                    "内网地址「" + raw + "」不是合法 URL，期望形如 http://192.0.2.10:8123");
        }
    }

    // ==================== 两个模板 ====================

    /** TOML：frp 0.52+ */
    private static String buildToml(FrpServerDO server, String instanceName, String proxyName,
                                    LocalTarget local, Integer remotePort, LocalDateTime generatedAt) {
        StringBuilder sb = new StringBuilder(768);
        appendHeader(sb, "TOML", "适用 frp 0.52 及以上（0.52 起配置格式从 INI 换成 TOML）",
                server, instanceName, remotePort, generatedAt, "frpc.toml", "frpc -c frpc.toml");
        sb.append("serverAddr = \"").append(quote(server.getServerAddr())).append("\"\n");
        sb.append("serverPort = ").append(serverPort(server)).append("\n");
        sb.append("auth.token = \"").append(TOKEN_PLACEHOLDER).append("\"\n");
        sb.append("\n");
        sb.append("[[proxies]]\n");
        sb.append("name = \"").append(proxyName).append("\"\n");
        sb.append("type = \"tcp\"\n");
        sb.append("localIP = \"").append(quote(local.host())).append("\"\n");
        sb.append("localPort = ").append(local.port()).append("\n");
        sb.append("remotePort = ").append(remotePort).append("\n");
        return sb.toString();
    }

    /** INI：frp 0.51 及以前（含 0.44 那批最常见的版本） */
    private static String buildIni(FrpServerDO server, String instanceName, String proxyName,
                                   LocalTarget local, Integer remotePort, LocalDateTime generatedAt) {
        StringBuilder sb = new StringBuilder(768);
        appendHeader(sb, "INI", "适用 frp 0.51 及以前（0.52 起改成 TOML，装的是新版请选 TOML）",
                server, instanceName, remotePort, generatedAt, "frpc.ini", "frpc -c frpc.ini");
        sb.append("[common]\n");
        sb.append("server_addr = ").append(server.getServerAddr()).append("\n");
        sb.append("server_port = ").append(serverPort(server)).append("\n");
        sb.append("token = ").append(TOKEN_PLACEHOLDER).append("\n");
        sb.append("\n");
        sb.append("[").append(proxyName).append("]\n");
        sb.append("type = tcp\n");
        sb.append("local_ip = ").append(local.host()).append("\n");
        sb.append("local_port = ").append(local.port()).append("\n");
        sb.append("remote_port = ").append(remotePort).append("\n");
        return sb.toString();
    }

    // ==================== 内部工具 ====================

    /**
     * 文件头注释
     *
     * 「token 是占位符」这条提示必须写在文件里：用户往往是把内容复制到工单/群里
     * 找人帮看，提示放在页面上会被忽略，写在文件里才跟着内容一起走。
     */
    private static void appendHeader(StringBuilder sb, String formatName, String versionHint,
                                     FrpServerDO server, String instanceName, Integer remotePort,
                                     LocalDateTime generatedAt, String fileName, String runCommand) {
        sb.append("# 智能空间平台 · Home Assistant frp 客户端配置（").append(formatName).append("）\n");
        sb.append("# ").append(versionHint).append("\n");
        sb.append("# 实例：").append(nullToEmpty(instanceName)).append("\n");
        sb.append("# 生成时间：").append(generatedAt.format(TS_FORMAT)).append("\n");
        sb.append("# 服务端访问地址：http://").append(nullToEmpty(server.getServerAddr()))
                .append(":").append(remotePort).append("\n");
        sb.append("# 注意：auth.token 写的是占位符 ").append(TOKEN_PLACEHOLDER)
                .append("，请替换成 frps 的真实密钥后再启动；\n")
                .append("#       替换后的文件不要贴到公开渠道（群聊 / 工单 / 代码仓库）\n");
        sb.append("# 用法：保存为 ").append(fileName).append("，与 frpc 可执行文件放同一目录，执行 ")
                .append(runCommand).append("\n");
        sb.append("\n");
    }

    private static int serverPort(FrpServerDO server) {
        return server.getServerPort() == null ? 7000 : server.getServerPort();
    }

    /** slug 化：只留 [a-z0-9-]，别的字符当分隔符，连续分隔符压成一个 */
    private static String slugify(String instanceName) {
        String raw = instanceName == null ? "" : instanceName.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(raw.length());
        boolean pendingSeparator = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                if (pendingSeparator && sb.length() > 0) {
                    sb.append('-');
                }
                sb.append(c);
                pendingSeparator = false;
            } else {
                // 中文 / 空格 / 下划线 / 点号都归到分隔符，等下一个字母来决定要不要落 '-'
                pendingSeparator = true;
            }
        }
        String slug = sb.toString();
        if (slug.length() > SLUG_MAX_LENGTH) {
            slug = slug.substring(0, SLUG_MAX_LENGTH);
            // 截断可能停在 '-' 上，去掉尾巴免得出现 "ha-abc--1024"
            slug = slug.replaceAll("-+$", "");
        }
        return slug;
    }

    /** TOML 字符串转义（token 里偶尔出现引号或反斜杠） */
    private static String quote(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 解析出来的 HA 内网坐标 */
    public record LocalTarget(String host, int port) {
    }

}
