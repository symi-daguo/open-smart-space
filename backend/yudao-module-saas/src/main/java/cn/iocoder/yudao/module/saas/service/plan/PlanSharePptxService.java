/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.sl.usermodel.Insets2D;
import org.apache.poi.sl.usermodel.PictureData;
import org.apache.poi.sl.usermodel.ShapeType;
import org.apache.poi.sl.usermodel.TableCell;
import org.apache.poi.sl.usermodel.TextParagraph.TextAlign;
import org.apache.poi.sl.usermodel.VerticalAlignment;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFPictureData;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTableRow;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTextCharacterProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTextFont;
import org.openxmlformats.schemas.presentationml.x2006.main.CTShape;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * 客户演示册 PPTX 生成（7 页，正文全部为可编辑文本 / 表格）
 *
 * <p>数据只来自 {@link PlanSharePublicRespVO} —— 也就是已经过 token 校验、
 * 剥过价格与内部备注的那一份。这里不查库、不接任何 id 参数，
 * 所以不存在「换个 planId 导出别家方案」的路径。
 *
 * <p>七页口径对齐前端 <code>plan-deck/index.html</code> 的 buildModel：
 * 封面 / 户型总览 / 3D 视角 / 空间清单 / 设备清单 / 场景演示 / 封底。
 * 字段缺失一律给中文兜底，不抛 NPE、不出空白页。
 *
 * <p>唯一的非文本元素是第 3 页的 3D 效果图：方案里有装修渲染图就嵌进 PPT，
 * 没有（或下载失败）自动退回纯文字版式 —— 图片是加分项，不能变成导出失败的开关。
 */
@Slf4j
@Service
public class PlanSharePptxService {

    private static final String BRAND = "智能空间平台";
    private static final String FONT = "Microsoft YaHei"; // 微软雅黑
    private static final int PAGE_W = 12192000;           // 16:9
    private static final int PAGE_H = 6858000;
    /** 左右安全边距（0.5 英寸）；所有正文都从这条线起排，保证 7 页视觉基线一致 */
    private static final double M = 720000;
    /** 正文可用宽度 = 页宽 - 左右边距 */
    private static final double CONTENT_W = PAGE_W - M * 2;

    // ==================== 演示册设计令牌（与前端 HTML 演示册同源） ====================
    // 原来这套是"白底 + 深蓝字"，投影出来像一份 Word 文档；改成深底 + 高亮蓝，
    // 与客户看到的方案册/官网同一个视觉语言，才像"方案册"而不是"打印件"。
    private static final Color C_PRIMARY = new Color(0x16, 0x77, 0xFF);     // 主色：强调、条形、场景标题
    private static final Color C_DARK = new Color(0x15, 0x14, 0x1A);        // 深色页底
    private static final Color C_BODY = new Color(0x3B, 0x41, 0x51);        // 浅色页正文
    private static final Color C_SURFACE = new Color(0xFB, 0xFB, 0xFE);     // 浅色页底
    private static final Color C_LINE = new Color(0xE4, 0xE6, 0xE6);        // 描边
    private static final Color C_ZEBRA = new Color(0xF5, 0xF7, 0xFA);       // 斑马纹
    private static final Color C_NORD_BLUE = new Color(0x88, 0xC0, 0xD0);   // 冷色点缀：副标题/分割线/图框
    private static final Color C_NORD_TEAL = new Color(0x8F, 0xBC, 0xBB);   // 数据高亮：条形/设备状态

    /**
     * 深色页正文用 #C9D1D9 而不是纯白
     *
     * <p>纯白 #FFFFFF 压在 #15141A 上对比度约 17:1，单页看很"脆"，但客户是连着翻 7 页、
     * 或者投在会议室大屏上，长时间盯着高对比白字会出现光晕（halation）——白字边缘发虚、
     * 越看越累。#C9D1D9 把对比度降到约 11:1，仍然远高于 WCAG AA 要求的 4.5:1，
     * 深底上读起来"柔但不灰"；纯白只留给标题和关键数字，层级反而更清楚。
     * 这也是 Nord 深色主题统一采用的正文色。
     */
    private static final Color C_ON_DARK = new Color(0xC9, 0xD1, 0xD9);
    private static final Color C_ON_DARK_MUTED = new Color(0x8F, 0x9B, 0xA8); // 深色页次要文字
    private static final Color C_FOOT_DARK = new Color(0x5B, 0x6B, 0x80);     // 深色页页脚（刻意压低）
    private static final Color C_FOOT_LIGHT = new Color(0x8F, 0x9B, 0xA8);    // 浅色页页脚
    private static final Color C_ELEVATED = new Color(0x1C, 0x1B, 0x22);      // 深色页上的第二层表面（斑马纹/条槽）
    private static final Color C_GRID_DARK = new Color(0x2E, 0x2D, 0x36);     // 深色页细分割线/表格描边

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter DATE_CN =
            DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日", Locale.CHINA);
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA);

    /**
     * 生成并发闸门：2 核机器上最多同时跑 2 份
     *
     * <p>单次生成实测 ≈0.96s CPU + 大堆对象（POI 的 XMLSlideShow 是几十 MB 级）。
     * 5 个并发就能把这台 2 vCPU 的机器打满，同机其它接口（包括客户正在看的分享页）
     * 延迟跟着飙升。限流（30 次/分钟/IP）只压住了频率，压不住「同时一起算」。
     *
     * <p>用 tryAcquire 而不是 acquire：拿不到就立刻告诉客户稍后重试，
     * 不把请求堆在队列里 —— 排队的请求占着 Tomcat 线程和内存，反而更容易雪崩。
     */
    private static final Semaphore PPTX_GATE = new Semaphore(2);

    /** 缓存前缀；key 尾部带内容指纹，内容一变旧 key 自然不再命中 */
    private static final String CACHE_KEY_PREFIX = "saas:pptx:";

    /** 缓存 10 分钟：同一份内容反复下载不再重算，方案改了最多 10 分钟内自动刷新 */
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    // ==================== 3D 效果图（第 3 页配图） ====================

    /**
     * 单张图上限 5MB：与后台上传组件的 5MB 限制保持一致。
     *
     * <p>原来这里写 4MB，而 UploadImg 允许 5MB —— 设计师传一张 4.5MB 的 PNG 完全合法，
     * 导出时却被静默跳过、册子没有图，界面上没有任何提示。两边取同一个数。
     */
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    /**
     * 解码后像素上限 1600 万（约 4000×4000，一张 8K 渲染图的 1/3）。
     *
     * <p>4MB 只约束文件字节数，不约束解码内存：8000×6000 的 PNG 压缩后可能只有 3MB，
     * 解码却要 8000×6000×4 ≈ 192MB。本服务堆上限 448m 且开了 ExitOnOutOfMemoryError，
     * 一次免登录下载就能把整站打成 502 并重启。所以解码前先读文件头宽高，超限直接退回纯文字。
     */
    private static final long MAX_IMAGE_PIXELS = 16_000_000L;

    /** 下载超时 3 秒：导出是同步接口，不能让一个慢图床把客户请求拖到网关超时 */
    private static final Duration IMAGE_TIMEOUT = Duration.ofSeconds(3);

    /** 最多跟 3 跳重定向；每一跳都要重新校验域名（防 302 到内网） */
    private static final int MAX_REDIRECTS = 3;

    /**
     * 图片解码结果的进程内 LRU（key = 原始 URL）
     *
     * <p>只缓存 4 条、且只缓存 ≤3MB 的图：单张 4MB × 多张会把 2 核小机器的堆吃掉，
     * 而同一份方案的册子 10 分钟内本来就有 Redis 缓存，这里只是为了「换方案时少下一次」。
     */
    private static final int IMAGE_CACHE_MAX = 4;
    private static final int IMAGE_CACHE_MAX_BYTES = 3 * 1024 * 1024;
    private static final Map<String, byte[]> IMAGE_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                    return size() > IMAGE_CACHE_MAX;
                }
            });

    /**
     * 单一 HttpClient 复用连接池
     *
     * <p>显式 NEVER 重定向：默认策略会自己跟着 302 走，等于把「只允许自有域名」
     * 这道校验绕开了 —— 恶意/配置错误的地址先指到自有域名，再 302 到 127.0.0.1
     * 或云厂商元数据地址，服务端就成了内网探测器。所以每跳都由我们自己校验。
     */
    private static final HttpClient IMAGE_HTTP = HttpClient.newBuilder()
            .connectTimeout(IMAGE_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 对外站点根地址（如 {@code https://smart-space.example.com}）
     *
     * <p>PPTX 是**离线文件**，里面写相对路径 {@code /plan/viewer?...}，
     * 客户从 PowerPoint 复制到浏览器会解析成 {@code file:///plan/viewer}，打不开。
     *
     * <p>不硬编码域名（换域名部署就会写死错地址）：读配置；
     * 没有配就退回相对路径，至少不会给出一个错的绝对地址。生产需配 {@code yudao.web-url}。
     */
    @Value("${yudao.web-url:}")
    private String webUrl;

    /**
     * 允许服务端下载图片的自有域名（逗号分隔，默认就是线上站点）
     *
     * <p>为什么要有白名单：图片地址最终来自库里的 {@code render_image_light}，
     * 一旦有人把地址改成 {@code http://169.254.169.254/latest/meta-data/}，
     * 服务端就会拿着自己的网络身份去访问云厂商元数据 —— 这是最典型的 SSRF。
     * 白名单让「能取哪些 host」由配置决定，而不是由数据决定。
     *
     * <p>默认值取当前线上域名：{@code yudao.web-url} 没配时也能取到自有图；
     * 换域名部署时改这一项（或改 web-url）即可，不需要动代码。
     */
    @Value("${yudao.saas.pptx.image-hosts:smart-space.example.com}")
    private String imageHosts;

    /** 3D 画面快照最大字节数（1.5MB） */
    public static final int MAX_SNAPSHOT_BYTES = 1536 * 1024;
    /** 3D 画面快照最小像素尺寸 */
    private static final int SNAPSHOT_MIN_W = 320;
    private static final int SNAPSHOT_MIN_H = 180;
    /** 3D 画面快照最大像素边长 */
    private static final int SNAPSHOT_MAX_SIDE = 4096;

    /**
     * 校验并解码前端 3D 快照 data URL
     *
     * <p>只认 JPEG/PNG 的 base64 data URI；严格校验 base64、字节数、真实图片可解析与像素尺寸。
     * 任何不合规都抛 {@link IllegalArgumentException}（由控制器转 400 中文提示），
     * 不会把未经校验的二进制写进 PPTX。
     */
    public static byte[] decodeSnapshot(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String uri = raw.trim();
        String lowerHead = uri.substring(0, Math.min(uri.length(), 40)).toLowerCase(Locale.ROOT);
        boolean jpeg = lowerHead.startsWith("data:image/jpeg;base64,") || lowerHead.startsWith("data:image/jpg;base64,");
        boolean png = lowerHead.startsWith("data:image/png;base64,");
        if (!jpeg && !png) {
            throw new IllegalArgumentException("3D 快照格式不支持，仅接受 JPEG/PNG");
        }
        int comma = uri.indexOf(',');
        if (comma < 0) {
            throw new IllegalArgumentException("3D 快照格式无效");
        }
        String payload = uri.substring(comma + 1);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("3D 快照内容为空");
        }
        if (payload.length() > (MAX_SNAPSHOT_BYTES / 3 + 1) * 4 + 16) {
            throw new IllegalArgumentException("3D 快照超过 1.5MB，请缩小视图后重试");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("3D 快照编码无效");
        }
        if (bytes.length < 1024 || bytes.length > MAX_SNAPSHOT_BYTES) {
            throw new IllegalArgumentException("3D 快照大小需在 1KB~1.5MB 之间");
        }
        if (jpeg && !(bytes[0] == (byte) 0xFF && bytes.length > 2 && bytes[1] == (byte) 0xD8)) {
            throw new IllegalArgumentException("3D 快照不是有效的 JPEG 图片");
        }
        if (png && !(bytes.length > 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47)) {
            throw new IllegalArgumentException("3D 快照不是有效的 PNG 图片");
        }
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (iis == null) {
                throw new IllegalArgumentException("3D 快照不是有效图片");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("3D 快照不是有效图片");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w < SNAPSHOT_MIN_W || h < SNAPSHOT_MIN_H || w > SNAPSHOT_MAX_SIDE || h > SNAPSHOT_MAX_SIDE) {
                    throw new IllegalArgumentException("3D 快照尺寸需在 320×180 ~ 4096×4096 之间");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("3D 快照图片无法解析");
        }
        return bytes;
    }

    /** 生成 7 页可编辑 PPTX 的字节内容 */
    public byte[] generate(PlanSharePublicRespVO data) {
        return generate(data, null);
    }

    /**
     * 生成 7 页可编辑 PPTX，可选带入前端实时 3D 快照作为第 3 页画面
     *
     * @param data     已按 token 校验并脱敏的分享数据
     * @param snapshot 已通过 {@link #decodeSnapshot} 校验的 JPEG/PNG 字节；null 则回退读取方案渲染图
     */
    public byte[] generate(PlanSharePublicRespVO data, byte[] snapshot) {
        // buildModel 只是内存遍历（微秒级），放在闸门之外：命中缓存时连阀门都不用碰
        DeckModel m = buildModel(data);
        m.viewerUrl = buildViewerUrl(m);
        if (snapshot != null && snapshot.length > 0) {
            m.renderImage = snapshot;
            m.snapshot = true;
        }
        String cacheKey = cacheKey(m, snapshot);
        byte[] cached = cacheGet(cacheKey);
        if (cached != null) {
            return cached;
        }
        if (!PPTX_GATE.tryAcquire()) {
            log.warn("[pptx] 生成并发已满（{} 份在跑），planId={} 本次直接拒绝", 2, m.planId);
            throw new PptxBusyException("演示册正在生成，请 10 秒后重试");
        }
        try {
            byte[] bytes = render(m);
            cachePut(cacheKey, bytes);
            return bytes;
        } finally {
            PPTX_GATE.release();
        }
    }

    /** 并发闸门拒绝时抛的异常 */
    public static class PptxBusyException extends IllegalStateException {
        public PptxBusyException(String message) {
            super(message);
        }
    }

    /** 真正干活的那一段：POI 建 7 页并写出字节 */
    private byte[] render(DeckModel m) {
        // 图片只在缓存未命中时取：命中 Redis 的下载请求不会触发任何网络 IO；
        // 前端快照已预先放在 renderImage 时不再下载，避免用旧渲染图覆盖实时画面
        if (m.renderImage == null) {
            m.renderImage = loadRenderImage(m.renderImageUrl);
        }
        XMLSlideShow slideShow = new XMLSlideShow();
        // POI 的 setPageSize 把 Dimension 当「磅」（内部 Units.toEMU 再乘 12700），
        // 不是 EMU。960×540 磅 = 12192000×6858000 EMU，正好 16:9；
        // 直接传 EMU 数值会溢出成 Integer.MAX_VALUE，页面变成正方形的巨幅画布。
        slideShow.setPageSize(new Dimension(PAGE_W / 12700, PAGE_H / 12700));
        try {
            cover(slideShow.createSlide(), m);
            overview(slideShow.createSlide(), m);
            threeD(slideShow.createSlide(), m);
            rooms(slideShow.createSlide(), m);
            devices(slideShow.createSlide(), m);
            scenes(slideShow.createSlide(), m);
            back(slideShow.createSlide(), m);
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                slideShow.write(out);
                return out.toByteArray();
            } catch (IOException e) {
                throw new IllegalStateException("PPTX 生成失败", e);
            }
        } finally {
            try {
                slideShow.close();
            } catch (IOException ignore) {
                // 关闭失败不影响已经写出的字节
            }
        }
    }

    /**
     * 缓存 key 与版式版本。
     *
     * <p>指纹直接取「已经建好、马上要渲染进 PPT 的那份模型」：名字/面积/家具数/设备/场景
     * 任一变化，key 就变，缓存天然失效，不会出现「方案改了、客户还在下载旧册子」。
     * 没有用 {@code plan.updatedAt}，因为分享接口的 VO 不带方案更新时间，为它多查一次库不值当。
     *
     * <p>版式版本号也必须进指纹。
     *
     * <p>缓存键此前只有业务数据（房间/设备/场景/图片地址），所以只改渲染逻辑时
     * 会命中旧缓存、把上一版册子继续发出去——本轮改设备表取数顺序就踩到了。
     * 以后凡是动版式/配色，把这里 +1 即可让旧缓存自然失效。
     */
    private static final int RENDER_VERSION = 4;

    private static String cacheKey(DeckModel m, byte[] snapshot) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("v:").append(RENDER_VERSION).append('|');
        sb.append(m.planId).append('|').append(m.planName).append('|').append(m.customer)
                .append('|').append(m.viewerUrl).append('|').append(m.roomCount)
                .append('|').append(m.furnitureTotal).append('|').append(m.areaTotal)
                .append('|').append(m.floorCount).append('|').append(m.boundCount);
        // 图片地址也进指纹：设计师换了渲染图，不能还发 10 分钟前那张旧图。
        // 只取 hashCode 不取原文 —— data: URI 可能有几百 KB，塞进 Redis key 不合适。
        sb.append("|img:").append(m.renderImageUrl == null ? 0 : m.renderImageUrl.hashCode());
        // 实时 3D 快照也进指纹（哈希 + 长度），同一方案不同视角/状态的快照不会互相命中旧缓存
        sb.append("|snap:").append(snapshot == null ? "0" : Integer.toHexString(java.util.Arrays.hashCode(snapshot)) + ":" + snapshot.length);
        for (RoomRow r : m.rooms) {
            sb.append("|r:").append(r.label).append(',').append(r.areaValue)
                    .append(',').append(r.furn).append(',').append(r.devices).append(',').append(r.floor);
        }
        for (DeviceRow d : m.devices) {
            sb.append("|d:").append(d.room).append(',').append(d.name).append(',')
                    .append(d.type).append(',').append(d.qty);
        }
        for (SceneRow s : m.scenes) {
            sb.append("|s:").append(s.name).append(',').append(s.count).append(',').append(s.summary);
        }
        return CACHE_KEY_PREFIX + m.token + ":"
                + Integer.toHexString(sb.toString().hashCode()) + "-" + sb.length();
    }

    /**
     * 读缓存
     *
     * <p>PPTX 是二进制，用 base64 塞进 StringRedisTemplate（30~40KB 的册子 → 50KB 字符串），
     * 不为了这一段另配一个 byte[] 序列化器。Redis 不可用就当没命中，直接重新生成。
     */
    private byte[] cacheGet(String key) {
        try {
            String value = stringRedisTemplate.opsForValue().get(key);
            return value == null || value.isEmpty() ? null : Base64.getDecoder().decode(value);
        } catch (RuntimeException e) {
            log.warn("[pptx] 读缓存失败，改为直接生成：{}", e.getMessage());
            return null;
        }
    }

    /** 写缓存；失败不影响本次下载 */
    private void cachePut(String key, byte[] bytes) {
        try {
            stringRedisTemplate.opsForValue()
                    .set(key, Base64.getEncoder().encodeToString(bytes), CACHE_TTL);
        } catch (RuntimeException e) {
            log.warn("[pptx] 写缓存失败（不影响本次下载）：{}", e.getMessage());
        }
    }

    /**
     * PPTX 里展示的演示地址
     *
     * <p>配了 {@code yudao.web-url} 就拼绝对地址（客户复制到浏览器能直接打开）；
     * 没配则退回相对路径 —— 客户从 PDF/PPT 复制出去会打不开，但至少不会写死一个错域名。
     */
    private String buildViewerUrl(DeckModel m) {
        String path = "/plan/viewer?id=" + m.planId + "&token=" + m.token;
        if (webUrl == null || webUrl.isBlank()) {
            return path;
        }
        String base = webUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path;
    }

    // ==================== 七页 ====================

    /**
     * 01 封面：深底满版
     *
     * <p>深底 + 40pt 纯白标题 + #88C0D0 副标题，右侧有渲染图时满高出血、文字自动收窄到左半。
     * 不做半透明蒙层：蒙层在 WPS / LibreOffice 上的叠加差异很大（同一份 pptx 打开白一块灰一块），
     * 改用"留白 + 出血图"更稳，也更接近官网首屏的做法。
     */
    private static void cover(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_DARK);
        boolean withImage = m.renderImage != null && drawCoverImage(slide, m.renderImage);
        double textW = withImage ? 5400000 : CONTENT_W;
        double statSize = withImage ? 12 : 14;

        addText(slide, M, 980000, textW, 300000,
                BRAND + " · SMART HOME SOLUTION", 14, C_NORD_BLUE, true);
        addText(slide, M, 1560000, textW, 1400000, m.planName, 40, Color.WHITE, true);
        // 标题占一行还是两行，无法在生成时精确测量（字体在客户机上才最终确定）。
        // 有图时左栏窄、标题大概率折两行 → 下半段整体压到 3.06M；无图时满宽基本一行 → 收到 2.70M，
        // 避免"标题下空出一大块、像少画了一个元素"。
        double blockY = withImage ? 3060000 : 2700000;
        // 标题下一小段主色短线：给大字一个"落脚点"，否则深底上文字看着是浮着的
        addRect(slide, M, blockY, 1100000, 28000, C_PRIMARY, null, 0);
        addText(slide, M, blockY + 180000, textW, 400000, "致 " + m.customer, 19, C_NORD_BLUE, false);
        addText(slide, M, blockY + 800000, textW, 560000,
                "空间 " + m.roomCount + " 个    ·    家具 " + m.furnitureTotal + " 件    ·    设备 "
                        + m.devices.size() + " 项    ·    场景 " + m.scenes.size() + " 个",
                statSize, C_ON_DARK, false);
        addText(slide, M, blockY + 1420000, textW, 340000,
                "生成日期：" + LocalDateTime.now().format(DATE_CN), 12, C_ON_DARK_MUTED, false);
        if (hasText(m.planId)) {
            addText(slide, M, blockY + 1820000, textW, 340000,
                    "方案编号：" + m.planId, 12, C_ON_DARK_MUTED, false);
        }
        // 右下角细分割线 + 页脚：压住整个版面，同时把页脚和正文分开。
        // 有出血图时页脚只能待在左栏 —— 图上放 #5B6B80 的页码等于没写（自检时实测看不清）。
        if (withImage) {
            addRect(slide, M, 6150000, 5400000, 12700, C_GRID_DARK, null, 0);
            addText(slide, M, 6320000, 4000000, 280000,
                    BRAND + " · 方案演示册", 10, C_FOOT_DARK, false);
            addText(slide, 3720000, 6320000, 2400000, 280000, "01 / 07", 10, C_FOOT_DARK, false,
                    TextAlign.RIGHT);
        } else {
            addRect(slide, 7000000, 6150000, 4420000, 12700, C_GRID_DARK, null, 0);
            footer(slide, "01 / 07", true);
        }
    }

    /**
     * 02 户型总览：左侧四个大号数字，右侧面积条形图
     *
     * <p>原来是一张"空间/面积"小表格，在深底上表格线会显得又碎又廉价；
     * 改成横向条形，长度直接表达面积占比，第一名用主色 #1677FF、其余用 #8FBCBB 双色区分，
     * 数字统一右对齐、16pt 纯白 —— 客户扫一眼就知道哪间房最大。
     * 表格里的"空间 + 面积"两列信息一条没少，只是换了呈现方式。
     */
    private static void overview(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_DARK);
        header(slide, "FLOORPLAN", "户型总览", "按方案房间区域统计，空间与面积一目了然", "02 / 07", true);

        statBlock(slide, M, 1920000, "空间数量", m.roomCount + " 个");
        statBlock(slide, M, 2800000, "家具件数", m.furnitureTotal + " 件");
        statBlock(slide, M, 3680000, "套内净面积",
                m.areaTotal == null ? "—" : stripZeros(m.areaTotal) + " ㎡");
        statBlock(slide, M, 4560000, "楼层数量", m.floorCount + " 层");

        double bx = 5500000;
        double bw = 5920000;
        addText(slide, bx, 1920000, bw, 280000, "面积前六的空间", 11, C_ON_DARK_MUTED, true);
        if (m.areaTop.isEmpty()) {
            addText(slide, bx, 2360000, bw, 400000, "该方案暂无户型数据", 14, C_ON_DARK, false);
        } else {
            double max = 0;
            for (RoomRow r : m.areaTop) {
                max = Math.max(max, r.areaValue == null ? 0 : r.areaValue.doubleValue());
            }
            double nameW = 4300000;
            double trackW = 4300000;
            double valueW = 1520000;
            for (int i = 0; i < m.areaTop.size(); i++) {
                RoomRow r = m.areaTop.get(i);
                double y0 = 2340000 + i * 560000d;
                double v = r.areaValue == null ? 0 : r.areaValue.doubleValue();
                double ratioW = max <= 0 ? 0 : Math.max(60000, trackW * v / max);
                // 条槽用第二层深灰垫底：没有槽时短条只剩一根悬空的线，读不出"占比"这个意思
                addRect(slide, bx, y0 + 330000, trackW, 90000, C_ELEVATED, null, 0);
                addRect(slide, bx, y0 + 330000, ratioW, 90000,
                        i == 0 ? C_PRIMARY : C_NORD_TEAL, null, 0);
                addText(slide, bx, y0, nameW, 260000, r.label, 12, C_ON_DARK, false);
                addText(slide, bx + bw - valueW, y0 - 60000, valueW, 320000,
                        r.areaText(), 16, Color.WHITE, true, TextAlign.RIGHT);
            }
        }

        StringBuilder hint = new StringBuilder();
        if (m.areaEstimated) {
            hint.append("面积为按比例估算");
        }
        if (m.roomCount == 0) {
            hint.append("方案中没有可用的房间区域，户型示意图暂不展示");
        }
        if (hint.length() > 0) {
            addText(slide, M, 5900000, CONTENT_W, 320000,
                    hint.toString(), 11, C_ON_DARK_MUTED, false);
        }
    }

    /** 03 3D 视角：深底 + 左图（#88C0D0 细框）右文 */
    private static void threeD(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_DARK);
        header(slide, "3D VIEW", "3D 视角", "在三维场景里查看空间关系、家具摆放与灯光效果", "03 / 07", true);

        boolean withImage = m.renderImage != null && drawRenderImage(slide, m.renderImage);
        if (withImage) {
            // 右侧文字列：从 6.35M 开始，宽 5.07M，避开左侧图片（图框右缘约 6.18M）
            double x = 6350000;
            double w = 5070000;
            addText(slide, x, 1900000, w, 560000,
                    "进入 3D 交互演示，支持自由旋转、楼层切换、视角预设与设备联动。",
                    15, C_ON_DARK, false);
            // 地址单独放进一张深色卡片：URL 是这一页唯一"要客户动手"的信息，
            // 混在正文里会被当成小字略过；卡片也顺手把右栏的空白填掉。
            urlCard(slide, x, 2560000, w, m.viewerUrl);
            addText(slide, x, 3620000, w, 560000,
                    "查看方式：用浏览器打开上面的地址，即可查看可交互的 3D 户型。",
                    13, C_ON_DARK, false);
            addText(slide, x, 4260000, w, 500000,
                    m.snapshot
                            ? "本页为导出时的 3D 实时画面快照；交互控制请用浏览器打开演示地址。"
                            : "本 PPT 为可编辑静态演示册，3D 画面需在浏览器中联网打开。",
                    11, C_ON_DARK_MUTED, false);
            addText(slide, M, 5450000, 5400000, 300000,
                    m.snapshot ? "3D 实时画面快照 · 实际效果以现场为准" : "方案效果图 · 实际效果以现场为准",
                    10, C_ON_DARK_MUTED, false);
            return;
        }

        addText(slide, M, 1900000, CONTENT_W, 500000,
                "进入 3D 交互演示，支持自由旋转、楼层切换、视角预设与设备联动。",
                18, C_ON_DARK, false);
        urlCard(slide, M, 2520000, CONTENT_W, m.viewerUrl);
        addText(slide, M, 3580000, CONTENT_W, 460000,
                "查看方式：用浏览器打开上面的地址，即可查看可交互的 3D 户型。",
                16, C_ON_DARK, false);
        addText(slide, M, 4160000, CONTENT_W, 460000,
                "本 PPT 为可编辑静态演示册，3D 画面需在浏览器中联网打开。",
                14, C_ON_DARK_MUTED, false);
        addText(slide, M, 4740000, CONTENT_W, 460000,
                "提示：请向方案顾问索取完整分享链接，链接有效期以分享设置为准。",
                14, C_ON_DARK_MUTED, false);
    }

    /**
     * 演示地址卡片：小字标签 + 主色地址
     *
     * <p>高度固定 860000 EMU（约 68pt）：标签一行 + 地址一到两行正好填满。
     * 之前按内容给 1.1M 高，URL 只有一行时卡片下半截是空的，看着像"没画完的方块"。
     */
    private static void urlCard(XSLFSlide slide, double x, double y, double w, String url) {
        double h = 860000;
        addRect(slide, x, y, w, h, C_ELEVATED, C_GRID_DARK, 0.75);
        // 左侧一根 3pt 主色竖条：卡片没有任何装饰时会像"一个底色块"，这根条把视线钉在标签上
        addRect(slide, x, y, 38000, h, C_PRIMARY, null, 0);
        addText(slide, x + 200000, y + 120000, w - 400000, 240000,
                "演示地址：", 10, C_ON_DARK_MUTED, false);
        addText(slide, x + 200000, y + 360000, w - 520000, h - 400000, url, 12, C_NORD_BLUE, false);
    }

    /** 04 空间清单：浅底 #FBFBFE，与前面的深色页交替，翻页有节奏 */
    private static void rooms(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_SURFACE);
        header(slide, "SPACES", "空间清单", "逐间核对面积、家具与设备配置", "04 / 07", false);

        if (m.rooms.isEmpty()) {
            addText(slide, M, 1920000, CONTENT_W, 460000,
                    "该方案暂无空间数据", 20, C_DARK, true);
            addText(slide, M, 2460000, CONTENT_W, 400000,
                    "房间信息未配置，空间清单暂不展示。", 14, C_BODY, false);
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (RoomRow r : m.rooms) {
            rows.add(new String[]{
                    r.label,
                    r.areaText(),
                    r.furn + " 件",
                    r.devices > 0 ? r.devices + " 项" : "未配置",
                    r.floor
            });
        }
        // 最多 13 行：第 14 行起会压到页脚。表格里多出来的部分给"其余 N 项"一行，不静默丢
        addTable(slide, M, 1920000, CONTENT_W, 200000,
                new String[]{"空间", "面积", "家具", "设备", "标注楼层"},
                rows, 13, new double[]{2.2, 1.3, 1.1, 1.1, 1.6}, SKIN_LIGHT);
    }

    /**
     * 05 设备清单：深底
     *
     * <p>设备状态用色：数量（"×N"）是"已配置/开启"的口径，用 #8FBCBB；
     * "未分配空间"这类没落位的用 #5B6B80 压灰 —— 一眼能分出"配好了"和"待确认"。
     */
    private static void devices(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_DARK);
        header(slide, "DEVICES", "设备清单", "按空间分组的智能设备与点位", "05 / 07", true);

        if (m.devices.isEmpty()) {
            addText(slide, M, 1920000, CONTENT_W, 460000,
                    "该方案暂未配置智能设备", 20, Color.WHITE, true);
            addText(slide, M, 2460000, CONTENT_W, 620000,
                    "本方案只包含户型与家具布置，设备点位与场景联动可在确认后补充。",
                    14, C_ON_DARK, false);
            return;
        }

        // 未分配空间排到最后，与前端口径一致
        List<DeviceRow> sorted = new ArrayList<>(m.devices);
        sorted.sort(Comparator.comparing(d -> "未分配空间".equals(d.room) ? 1 : 0));
        int rooms = 0;
        String lastRoom = null;
        for (DeviceRow d : sorted) {
            if (!d.room.equals(lastRoom)) {
                rooms++;
                lastRoom = d.room;
            }
        }
        addText(slide, M, 1900000, CONTENT_W, 360000,
                "共 " + m.devices.size() + " 项设备点位    ·    已接入 HA " + m.boundCount
                        + " 台    ·    覆盖 " + rooms + " 个空间",
                14, C_NORD_TEAL, true);

        /*
         * 表格只放前 13 行，所以不能直接按排序取前 13 —— 客厅一家就有 12 个点位，
         * 取前 13 会变成「整页全是客厅」，客户会误以为别的房间没有设备。
         * 这里按空间轮流取（每个空间先出 1 条，再出第 2 条……），保证一页能看到所有房间。
         * 未分配空间排最后，不占前面房间的名额。
         */
        java.util.Map<String, java.util.List<DeviceRow>> byRoom = new java.util.LinkedHashMap<>();
        for (DeviceRow d : sorted) {
            byRoom.computeIfAbsent(d.room, k -> new ArrayList<>()).add(d);
        }
        List<DeviceRow> interleaved = new ArrayList<>();
        for (int round = 0; ; round++) {
            boolean any = false;
            for (java.util.List<DeviceRow> list : byRoom.values()) {
                if (round < list.size()) {
                    interleaved.add(list.get(round));
                    any = true;
                }
            }
            if (!any) {
                break;
            }
        }
        List<String[]> rows = new ArrayList<>();
        for (DeviceRow d : interleaved) {
            rows.add(new String[]{d.room, d.name, d.type, "×" + d.qty});
        }
        // 最多 13 行：12pt 字 + 1.5pt 上下内边距时每行约 17.4pt，13 行 + 表头 + "其余 N 项" 正好落在页脚上方。
        // 旧版本给 18 行，20 台设备时表格直接跑出页面下半截，越界部分等于没写
        XSLFTable table = addTable(slide, M, 2280000, CONTENT_W, 180000,
                new String[]{"空间", "设备名称", "类型", "数量"}, rows, 13,
                new double[]{1.8, 3.4, 1.2, 0.8}, SKIN_DARK);
        // 数量列统一染成"开启色"；未分配空间那一格压灰，充当"未落位"
        paintColumn(table, 3, C_NORD_TEAL, true);
        paintCells(table, 0, "未分配空间", C_FOOT_DARK, false);
    }

    /**
     * 06 场景演示：浅底卡片
     *
     * <p>白底卡片 + #E4E6E6 描边 + 主色左竖条，场景名用主色 #1677FF。
     * 用卡片而不是表格：场景条数少，表格铺不满一页，下半张会全是空白。
     */
    private static void scenes(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_SURFACE);
        header(slide, "SCENES", "场景演示", "一键切换灯光、窗帘与空调的联动效果", "06 / 07", false);

        if (m.scenes.isEmpty()) {
            addText(slide, M, 1920000, CONTENT_W, 460000,
                    "该方案暂未配置场景", 20, C_DARK, true);
            addText(slide, M, 2460000, CONTENT_W, 620000,
                    "场景联动可在设备点位确认后，按生活习惯定制（如回家、离家、观影、睡眠）。",
                    14, C_BODY, false);
            return;
        }
        addText(slide, M, 1920000, CONTENT_W, 360000,
                "共 " + m.scenes.size() + " 个场景，顺序执行、一键触发。",
                14, C_PRIMARY, true);
        sceneCards(slide, m);
    }

    /**
     * 场景卡片网格（两列）
     *
     * <p>为什么不用表格：场景通常只有 4~8 条，表格铺不满一页，页面下半张全是空白；
     * 卡片能把纵向空间用起来，也才担得起"场景卡片描边 #E4E6E6、标题主色"这个要求。
     *
     * <p>最多铺 8 张（4 行）：再多就压缩到每行不足 70pt，标题和明细会挤在一起；
     * 超出的部分沿用表格页的做法给一行"其余 N 个场景详见方案系统"，不静默丢数据。
     */
    private static void sceneCards(XSLFSlide slide, DeckModel m) {
        int maxCards = 8;
        int shown = Math.min(m.scenes.size(), maxCards);
        int rows = (shown + 1) / 2;
        double gapX = 300000;
        double gapY = 200000;
        double cardW = (CONTENT_W - gapX) / 2;
        double top = 2440000;
        // 场景多于 8 个时，网格下方还要写一行“其余 N 个场景”，必须先让出这一行，
        // 否则 4 行卡片 + 提示行会与 6.32M 处的页脚重叠（9 个场景即可复现）
        double bottom = 6100000 - (m.scenes.size() > maxCards ? 330000 : 0);
        double h = Math.min(1300000, (bottom - top - gapY * (rows - 1)) / rows);
        for (int i = 0; i < shown; i++) {
            SceneRow s = m.scenes.get(i);
            double x = M + (i % 2) * (cardW + gapX);
            double y = top + (i / 2) * (h + gapY);
            addRect(slide, x, y, cardW, h, Color.WHITE, C_LINE, 1.0);
            addRect(slide, x, y, 38000, h, C_PRIMARY, null, 0);
            addText(slide, x + 240000, y + 150000, cardW - 1700000, 300000,
                    s.name, 15, C_PRIMARY, true);
            addText(slide, x + cardW - 1300000, y + 170000, 1100000, 260000,
                    s.count + " 动作", 11, C_FOOT_LIGHT, false, TextAlign.RIGHT);
            addText(slide, x + 240000, y + h - 440000, cardW - 480000, 340000,
                    s.summary, 11, C_BODY, false);
        }
        if (m.scenes.size() > shown) {
            double y = top + rows * h + (rows - 1) * gapY + 140000;
            addText(slide, M, y, CONTENT_W, 300000,
                    "…… 其余 " + (m.scenes.size() - shown) + " 个场景详见方案系统",
                    11, C_FOOT_LIGHT, false);
        }
    }

    /** 07 封底：深底居中，一行 #88C0D0 联系方式收尾 */
    private static void back(XSLFSlide slide, DeckModel m) {
        pageBg(slide, C_DARK);
        addText(slide, M, 1520000, CONTENT_W, 300000,
                BRAND + " · SMART HOME SOLUTION", 13, C_NORD_BLUE, true, TextAlign.CENTER);
        addText(slide, M, 2020000, CONTENT_W, 800000, "谢谢观看", 40, Color.WHITE, true, TextAlign.CENTER);
        // 居中的一小段冷色分割线：把"谢谢观看"和下面的方案信息分开，避免大片深底显得空
        addRect(slide, 5596000, 2940000, 1000000, 22000, C_NORD_BLUE, null, 0);
        addText(slide, M, 3180000, CONTENT_W, 400000,
                m.planName + " · 期待与您一起把家变成更懂生活的空间", 16, C_ON_DARK, false,
                TextAlign.CENTER);
        addText(slide, M, 3860000, CONTENT_W, 380000,
                "方案顾问：请联系您的专属顾问    联系电话：＿＿＿＿＿＿＿＿",
                13, C_NORD_BLUE, false, TextAlign.CENTER);
        addText(slide, M, 4320000, CONTENT_W, 380000,
                "门店地址：＿＿＿＿＿＿＿＿", 13, C_ON_DARK_MUTED, false, TextAlign.CENTER);
        addRect(slide, M, 6150000, CONTENT_W, 12700, C_GRID_DARK, null, 0);
        addText(slide, M, 6320000, 9000000, 280000,
                "本册生成于 " + LocalDateTime.now().format(DATE_TIME) + " · " + BRAND,
                10, C_FOOT_DARK, false);
        addText(slide, 8300000, 6320000, 3120000, 280000, "07 / 07", 10, C_FOOT_DARK, false,
                TextAlign.RIGHT);
    }

    // ==================== 版式工具 ====================

    /**
     * 设置页面底色
     *
     * <p>必须在 slide 自己身上显式写 {@code p:bg}：POI 的 {@code slide.getBackground()}
     * 在 slide 没有 bg 时会**返回母版/版式的背景对象**，直接 setFillColor 会把整个版式染黑，
     * 而 7 页共用同一个空白版式 —— 等于把浅色页（P4/P6）也一起改掉。
     */
    private static void pageBg(XSLFSlide slide, Color color) {
        var csld = slide.getXmlObject().getCSld();
        if (!csld.isSetBg()) {
            csld.addNewBg();
        }
        slide.getBackground().setFillColor(color);
    }

    /**
     * 画一个矩形（装饰条 / 分割线 / 条形图的条）
     *
     * <p>fill 或 line 传 null 分别表示"不填充""不要描边"。必须显式写 noFill：
     * POI 新建的自选图形带 {@code p:style} 主题引用，不砍掉的话 PowerPoint 会补一层
     * 主题描边和阴影，深底上就是一圈脏边；所以这里把 p:style 整个 unset。
     */
    private static void addRect(XSLFSlide slide, double x, double y, double w, double h,
                                Color fill, Color line, double linePt) {
        XSLFAutoShape shape = slide.createAutoShape();
        shape.setShapeType(ShapeType.RECT);
        shape.setAnchor(rectEmu(x, y, w, h));
        if (shape.getXmlObject() instanceof CTShape ct && ct.isSetStyle()) {
            ct.unsetStyle();
        }
        shape.setFillColor(fill);
        shape.setLineColor(line);
        if (line != null) {
            shape.setLineWidth(linePt > 0 ? linePt : 1.0);
        }
    }

    /** 02 页用的数字块：小字标签 + 26pt 纯白数字 */
    private static void statBlock(XSLFSlide slide, double x, double y, String label, String value) {
        addText(slide, x, y, 4400000, 280000, label, 11, C_ON_DARK_MUTED, false);
        addText(slide, x, y + 300000, 4400000, 500000, value, 26, Color.WHITE, true);
    }

    private static void header(XSLFSlide slide, String kicker, String title, String sub,
                               String pageNo, boolean dark) {
        addText(slide, M, 380000, CONTENT_W, 280000, kicker, 11,
                dark ? C_NORD_TEAL : C_PRIMARY, true);
        addText(slide, M, 680000, CONTENT_W, 600000, title, 30,
                dark ? Color.WHITE : C_DARK, true);
        if (hasText(sub)) {
            addText(slide, M, 1280000, CONTENT_W, 340000, sub, 13,
                    dark ? C_ON_DARK : C_BODY, false);
        }
        // 标题区收口线：2pt 主色短线，把"kicker/大标题/副标题"和正文彻底分开
        addRect(slide, M, 1680000, 640000, 22000, dark ? C_NORD_BLUE : C_PRIMARY, null, 0);
        footer(slide, pageNo, dark);
    }

    /** 页脚：左品牌、右页码；深色页 #5B6B80、浅色页 #8F9BA8，都是"看得见但不抢"的层级 */
    private static void footer(XSLFSlide slide, String pageNo, boolean dark) {
        Color c = dark ? C_FOOT_DARK : C_FOOT_LIGHT;
        addText(slide, M, 6320000, 6000000, 280000, BRAND + " · 方案演示册", 10, c, false);
        addText(slide, 8300000, 6320000, 3120000, 280000, pageNo, 10, c, false, TextAlign.RIGHT);
    }

    private static XSLFTextBox addText(XSLFSlide slide, double x, double y, double w, double h,
                                       String text, double size, Color color, boolean bold) {
        return addText(slide, x, y, w, h, text, size, color, bold, TextAlign.LEFT);
    }

    private static XSLFTextBox addText(XSLFSlide slide, double x, double y, double w, double h,
                                       String text, double size, Color color, boolean bold,
                                       TextAlign align) {
        XSLFTextBox box = slide.createTextBox();
        box.setAnchor(rectEmu(x, y, w, h));
        box.setWordWrap(true);
        // 内边距清零：默认文本框左右各 0.1 英寸，文字会比装饰线缩进 13px，
        // 和左对齐的分割线/色块对不上，一页里两种"左边线"最显廉价
        box.setInsets(new Insets2D(0, 0, 0, 0));
        // 显式顶对齐：不写 anchor 时不同渲染器（PowerPoint / WPS / LibreOffice）默认值不一致，
        // 文字在框内上下漂 10pt 就会出现「副标题压在表头上」或「离标题太远」
        box.setVerticalAlignment(VerticalAlignment.TOP);
        // createTextBox 自带一个空段落，直接沿用；再 addNewTextParagraph 会多出一整行空白，
        // 把文字顶到框的下半截（副标题因此压在表头上）
        XSLFTextParagraph paragraph = box.getTextParagraphs().isEmpty()
                ? box.addNewTextParagraph() : box.getTextParagraphs().get(0);
        // 只有真的需要居中/右对齐时才写 pPr：POI 一旦写 pPr 就会顺带塞一个空的 <a:defRPr/>，
        // 部分渲染器（LibreOffice）会拿它当段落默认字符属性，把 run 上的加粗吃掉。
        if (align != TextAlign.LEFT) {
            paragraph.setTextAlign(align);
        }
        XSLFTextRun run = paragraph.addNewTextRun();
        run.setText(nvl(text, ""));
        style(run, size, color, bold);
        return box;
    }

    /**
     * EMU → 磅
     *
     * <p><b>POI 的坐标 API 一律按「磅」解释入参</b>（内部 Units.toEMU 再 ×12700）。
     * 本类的常量是按 EMU 写的（720000 = 0.5 英寸），直接传给 setAnchor 会被再乘一次 12700，
     * 溢出成 Integer.MAX_VALUE —— 结果是 7 页每一页都是空白：所有形状都在画布外。
     * 所有几何入参必须经过这里换算。
     */
    private static Rectangle2D rectEmu(double x, double y, double w, double h) {
        return new Rectangle2D.Double(x / 12700d, y / 12700d, w / 12700d, h / 12700d);
    }

    /**
     * 表格一套配色
     *
     * <p>把"表头底/表头字/正文底/斑马纹/正文色/描边/首列强调/字号"打包，
     * 调用处只选 {@link #SKIN_DARK} / {@link #SKIN_LIGHT}，
     * 避免八种颜色散落在三处调用里（改一次要改三个地方）。
     */
    private static final class TableSkin {
        private final Color headerFill;
        private final Color headerText;
        private final Color bodyFill;
        private final Color bodyAltFill;
        private final Color bodyText;
        private final Color border;
        private final Color firstColText;
        private final double headerSize;
        private final double bodySize;

        private TableSkin(Color headerFill, Color headerText, Color bodyFill, Color bodyAltFill,
                          Color bodyText, Color border, Color firstColText,
                          double headerSize, double bodySize) {
            this.headerFill = headerFill;
            this.headerText = headerText;
            this.bodyFill = bodyFill;
            this.bodyAltFill = bodyAltFill;
            this.bodyText = bodyText;
            this.border = border;
            this.firstColText = firstColText;
            this.headerSize = headerSize;
            this.bodySize = bodySize;
        }
    }

    /** 深色页：表头压成第二层深灰，正文不填充（透出页底），斑马纹用 #1C1B22 */
    private static final TableSkin SKIN_DARK = new TableSkin(
            C_ELEVATED, C_ON_DARK_MUTED, null, C_ELEVATED, C_ON_DARK, C_GRID_DARK, null, 11, 12);
    /** 浅色页：表头 #15141A + 白字，白底 + #F5F7FA 斑马纹，描边 #E4E6E6 */
    private static final TableSkin SKIN_LIGHT = new TableSkin(
            C_DARK, Color.WHITE, Color.WHITE, C_ZEBRA, C_BODY, C_LINE, null, 12, 14);

    /** 单元格内边距（磅）：左右 7pt 让文字离框线远一点，上下只留 1.5pt —— 上下再多 1pt，14 行就顶出页脚 */
    private static final Insets2D CELL_INSETS = new Insets2D(1.5, 7.0, 1.5, 7.0);

    private static XSLFTable addTable(XSLFSlide slide, double x, double y, double w, double rowH,
                                      String[] headers, List<String[]> rows, int maxRows,
                                      double[] ratio, TableSkin skin) {
        int cols = headers.length;
        XSLFTable table = slide.createTable();
        // 砍掉默认表格样式：POI 建表默认套"中样式2-强调1"（蓝表头 + 蓝斑马纹），
        // 不关掉的话我们自己设的单元格底色在 PowerPoint / WPS 里会被主题样式再叠一层，
        // 深色页上就会出现"深灰底 + 蓝条纹"的花屏。
        var tblPr = table.getCTTable().getTblPr();
        if (tblPr != null) {
            if (tblPr.isSetTableStyleId()) {
                tblPr.unsetTableStyleId();
            }
            if (tblPr.isSetFirstRow()) {
                tblPr.unsetFirstRow();
            }
            if (tblPr.isSetBandRow()) {
                tblPr.unsetBandRow();
            }
        }
        double totalRatio = 0;
        for (double r : ratio) {
            totalRatio += r;
        }
        int[] widths = new int[cols];
        for (int i = 0; i < cols; i++) {
            widths[i] = (int) Math.round(w * ratio[i] / totalRatio);
        }

        XSLFTableRow head = table.addRow();
        // 行高按 EMU 设计，POI 要磅，统一除 12700
        head.setHeight(rowH * 1.3 / 12700d);
        for (int i = 0; i < cols; i++) {
            XSLFTableCell cell = head.addCell();
            cell.setText(headers[i]);
            cell.setInsets(CELL_INSETS);
            cell.setFillColor(skin.headerFill);
            styleCell(cell, skin.headerSize, skin.headerText, true);
            border(cell, skin.border);
        }
        for (int i = 0; i < cols; i++) {
            table.setColumnWidth(i, widths[i] / 12700d);
        }

        int shown = Math.min(rows.size(), maxRows);
        for (int i = 0; i < shown; i++) {
            XSLFTableRow row = table.addRow();
            row.setHeight(rowH / 12700d);
            String[] values = rows.get(i);
            Color fill = (i % 2 == 1) ? skin.bodyAltFill : skin.bodyFill;
            boolean firstCol = skin.firstColText != null;
            for (int j = 0; j < cols; j++) {
                XSLFTableCell cell = row.addCell();
                cell.setText(values == null || j >= values.length ? "" : nvl(values[j], ""));
                cell.setInsets(CELL_INSETS);
                if (fill != null) {
                    cell.setFillColor(fill);
                }
                boolean accent = firstCol && j == 0;
                styleCell(cell, skin.bodySize, accent ? skin.firstColText : skin.bodyText, accent);
                border(cell, skin.border);
            }
        }
        boolean truncated = rows.size() > shown;
        if (truncated) {
            XSLFTableRow row = table.addRow();
            row.setHeight(rowH / 12700d);
            XSLFTableCell cell = row.addCell();
            cell.setText("…… 其余 " + (rows.size() - shown) + " 项详见方案系统");
            cell.setInsets(CELL_INSETS);
            if (skin.bodyFill != null) {
                cell.setFillColor(skin.bodyFill);
            }
            styleCell(cell, skin.bodySize, skin.bodyText, false);
            border(cell, skin.border);
            for (int j = 1; j < cols; j++) {
                XSLFTableCell empty = row.addCell();
                empty.setText("");
                empty.setInsets(CELL_INSETS);
                if (skin.bodyFill != null) {
                    empty.setFillColor(skin.bodyFill);
                }
                border(empty, skin.border);
            }
        }
        double height = rowH * (1.3 + shown + (truncated ? 1 : 0));
        table.setAnchor(rectEmu(x, y, w, height));
        return table;
    }

    /** 四边细线；不设边框时单元格会继承主题的粗黑框，深底上非常扎眼 */
    private static void border(XSLFTableCell cell, Color color) {
        for (TableCell.BorderEdge edge : TableCell.BorderEdge.values()) {
            cell.setBorderColor(edge, color);
            cell.setBorderWidth(edge, 0.75);
        }
    }

    /** 把整列重新染色（设备清单的"数量/状态"列用） */
    private static void paintColumn(XSLFTable table, int col, Color color, boolean bold) {
        paintCells(table, col, null, color, bold);
    }

    /**
     * 按列批量改文字颜色；onlyText 非空时只改"内容等于该文案"的单元格
     *
     * <p>遍历顺序是 行 → 列，第 0 行是表头，这里整体跳过，避免把表头也染成状态色。
     */
    private static void paintCells(XSLFTable table, int col, String onlyText, Color color, boolean bold) {
        List<XSLFTableRow> all = table.getRows();
        for (int i = 1; i < all.size(); i++) {
            List<XSLFTableCell> cells = all.get(i).getCells();
            if (col >= cells.size()) {
                continue;
            }
            XSLFTableCell cell = cells.get(col);
            if (onlyText != null && !onlyText.equals(cell.getText())) {
                continue;
            }
            styleCell(cell, -1, color, bold);
        }
    }

    private static void styleCell(XSLFTableCell cell, double size, Color color, boolean bold) {
        for (XSLFTextParagraph paragraph : cell) {
            for (XSLFTextRun run : paragraph) {
                // size < 0 表示"只改颜色/粗细，不动字号"
                style(run, size < 0 ? run.getFontSize() : size, color, bold);
            }
        }
    }

    private static void style(XSLFTextRun run, double size, Color color, boolean bold) {
        run.setFontFamily(FONT);
        run.setFontSize(size);
        run.setFontColor(color);
        run.setBold(bold);
        // Latin typeface 对中文不生效，显式补一个 East Asian typeface
        try {
            CTTextCharacterProperties props = run.getRPr(true);
            CTTextFont ea = props.isSetEa() ? props.getEa() : props.addNewEa();
            ea.setTypeface(FONT);
        } catch (Throwable ignore) {
            // 极少数精简版 ooxml-schemas 没有 ea 节点：Latin 字体已设好，不影响生成
        }
    }

    // ==================== 数据建模（对齐 plan-deck 的 buildModel） ====================

    private static DeckModel buildModel(PlanSharePublicRespVO data) {
        DeckModel m = new DeckModel();
        PlanDesignerRespVO plan = data == null || data.getPlan() == null
                ? new PlanDesignerRespVO() : data.getPlan();

        m.planName = nvl(plan.getPlanName(), "全屋智能方案");
        m.planId = plan.getPlanId() == null ? "" : String.valueOf(plan.getPlanId());
        m.token = data == null ? "" : nvl(data.getToken(), "");

        // 分享出口会把 customerName 剥掉，所以这里同样兼容「册子封面副标题」兜底
        m.customer = nvl(plan.getCustomerName(), "");
        if (m.customer.isEmpty() && data != null && data.getDoc() != null
                && data.getDoc().getPages() != null) {
            for (PlanDocRespVO.PageVO page : data.getDoc().getPages()) {
                if (page != null && "cover".equals(page.getType()) && hasText(page.getSubtitle())) {
                    m.customer = page.getSubtitle().trim();
                    break;
                }
            }
        }
        if (m.customer.isEmpty()) {
            m.customer = "尊敬的客户";
        }

        List<PlanDesignerRespVO.FloorplanVO> floors = new ArrayList<>();
        if (plan.getFloorplans() != null) {
            floors.addAll(plan.getFloorplans());
        }
        floors.sort((a, b) -> {
            int c = Integer.compare(ia(a.getSort()), ia(b.getSort()));
            return c != 0 ? c : Integer.compare(ia(a.getFloorIndex()), ia(b.getFloorIndex()));
        });

        // 第 3 页配图：与前端 plan-deck 完全同一条回退链（亮色渲染图 → 暗色 → 平面图）
        m.renderImageUrl = pickRenderImageUrl(floors, data);

        Map<String, RoomRow> roomByRawName = new LinkedHashMap<>();
        Map<Long, String> roomNameById = new HashMap<>();
        BigDecimal areaTotal = BigDecimal.ZERO;
        boolean anyArea = false;
        int floorCount = 0;

        for (int fi = 0; fi < floors.size(); fi++) {
            PlanDesignerRespVO.FloorplanVO fp = floors.get(fi);
            String floorName = hasText(fp.getName()) ? fp.getName().trim() : "楼层 " + (fi + 1);
            BigDecimal scale = fp.getScaleRatio();
            boolean hasRoom = false;
            List<PlanDesignerRespVO.RoomVO> fpRooms =
                    fp.getRooms() == null ? Collections.emptyList() : fp.getRooms();
            for (PlanDesignerRespVO.RoomVO r : fpRooms) {
                hasRoom = true;
                RoomRow row = new RoomRow();
                row.rawName = nvl(r.getName(), "未命名空间");
                row.label = row.rawName;
                row.floor = floorName;
                row.furn = r.getFurnitureCount() == null ? 0 : r.getFurnitureCount();
                row.areaValue = r.getAreaSqm();
                if (row.areaValue == null && scale != null && scale.signum() > 0
                        && r.getRectW() != null && r.getRectH() != null
                        && r.getRectW().signum() > 0 && r.getRectH().signum() > 0) {
                    row.areaValue = r.getRectW().multiply(r.getRectH())
                            .divide(scale.multiply(scale), 2, RoundingMode.HALF_UP);
                    m.areaEstimated = true;
                }
                m.rooms.add(row);
                roomByRawName.putIfAbsent(row.rawName, row);
                if (r.getId() != null) {
                    roomNameById.put(r.getId(), row.rawName);
                }
                if (row.areaValue != null && row.areaValue.signum() > 0) {
                    areaTotal = areaTotal.add(row.areaValue);
                    anyArea = true;
                }
            }
            if (hasRoom) {
                floorCount++;
            }
            // 总数直接用装配阶段算好的（与每间房件数同一份口径）；没有时再自己解析兜底
            m.furnitureTotal += fp.getFurnitureTotal() != null
                    ? fp.getFurnitureTotal() : furnitureCount(fp);
        }
        m.floorCount = floorCount > 0 ? floorCount : 1;
        m.roomCount = m.rooms.size();
        m.areaTotal = anyArea ? areaTotal : null;

        // 同名空间加序号，避免清单出现多行完全一样的名字（与前端一致）
        Map<String, Integer> nameCount = new HashMap<>();
        for (RoomRow r : m.rooms) {
            nameCount.merge(r.rawName, 1, Integer::sum);
        }
        Map<String, Integer> seen = new HashMap<>();
        for (RoomRow r : m.rooms) {
            if (nameCount.get(r.rawName) > 1) {
                int n = seen.merge(r.rawName, 1, Integer::sum);
                r.label = r.rawName + "（" + n + "）";
            }
        }

        // 面积前六
        List<RoomRow> byArea = new ArrayList<>(m.rooms);
        byArea.sort((a, b) -> {
            BigDecimal left = b.areaValue == null ? BigDecimal.ZERO : b.areaValue;
            BigDecimal right = a.areaValue == null ? BigDecimal.ZERO : a.areaValue;
            return left.compareTo(right);
        });
        m.areaTop = byArea.subList(0, Math.min(6, byArea.size()));

        // 设备：优先方案清单条目，册子 devices 页作为补充
        for (PlanDesignerRespVO.FloorplanVO fp : floors) {
            List<PlanDesignerRespVO.ItemVO> items =
                    fp.getItems() == null ? Collections.emptyList() : fp.getItems();
            for (PlanDesignerRespVO.ItemVO item : items) {
                DeviceRow d = new DeviceRow();
                d.name = firstText(item.getProductName(), item.getProductModel(), "未命名设备");
                d.domain = nvl(item.getDeviceDomain(), "");
                d.type = domainLabel(d.domain);
                d.room = item.getRoomId() == null
                        ? "未分配空间" : nvl(roomNameById.get(item.getRoomId()), "未分配空间");
                d.qty = item.getQuantity() == null || item.getQuantity() <= 0 ? 1 : item.getQuantity();
                m.devices.add(d);
            }
        }
        if (m.devices.isEmpty() && data != null && data.getDoc() != null
                && data.getDoc().getPages() != null) {
            for (PlanDocRespVO.PageVO page : data.getDoc().getPages()) {
                if (page == null || !"devices".equals(page.getType()) || page.getDevices() == null) {
                    continue;
                }
                for (PlanDocRespVO.DeviceGroupVO group : page.getDevices()) {
                    if (group == null || group.getRows() == null) {
                        continue;
                    }
                    for (PlanDocRespVO.DeviceRowVO row : group.getRows()) {
                        if (row == null) {
                            continue;
                        }
                        DeviceRow d = new DeviceRow();
                        d.name = nvl(row.getName(), "未命名设备");
                        d.domain = nvl(group.getDomain(), "");
                        d.type = hasText(group.getLabel()) ? group.getLabel() : domainLabel(d.domain);
                        d.room = nvl(row.getRoomName(), "未分配空间");
                        d.qty = 1;
                        m.devices.add(d);
                    }
                }
            }
        }
        // 回填每间房的设备数
        for (DeviceRow d : m.devices) {
            RoomRow r = roomByRawName.get(d.room);
            if (r != null) {
                r.devices++;
            }
        }
        m.boundCount = data == null || data.getEntityItemMap() == null
                ? 0 : data.getEntityItemMap().size();

        // 场景
        List<PlanSharePublicRespVO.SceneVO> scenes =
                data == null || data.getScenes() == null ? Collections.emptyList() : data.getScenes();
        for (int i = 0; i < scenes.size(); i++) {
            PlanSharePublicRespVO.SceneVO s = scenes.get(i);
            SceneRow row = new SceneRow();
            row.name = hasText(s.getName()) ? s.getName().trim() : "场景 " + (i + 1);
            List<PlanSharePublicRespVO.ActionVO> actions =
                    s.getActions() == null ? Collections.emptyList() : s.getActions();
            row.count = actions.size();
            Map<String, Integer> byDomain = new LinkedHashMap<>();
            for (PlanSharePublicRespVO.ActionVO action : actions) {
                if (action == null) {
                    continue;
                }
                String key = hasText(action.getDomain()) ? action.getDomain() : "other";
                byDomain.merge(key, 1, Integer::sum);
            }
            List<Map.Entry<String, Integer>> entries = new ArrayList<>(byDomain.entrySet());
            entries.sort((a, b) -> {
                int c = Integer.compare(b.getValue(), a.getValue());
                return c != 0 ? c : a.getKey().compareTo(b.getKey());
            });
            List<String> parts = new ArrayList<>();
            for (int j = 0; j < Math.min(3, entries.size()); j++) {
                parts.add(domainLabel(entries.get(j).getKey()) + " " + entries.get(j).getValue());
            }
            row.summary = parts.isEmpty() ? "暂无动作明细" : String.join(" · ", parts);
            m.scenes.add(row);
        }
        return m;
    }

    private static int furnitureCount(PlanDesignerRespVO.FloorplanVO fp) {
        JsonNode arr = null;
        try {
            JsonNode parsed = MAPPER.readTree(nvl(fp.getFurnitureJson(), ""));
            if (parsed != null && parsed.isArray()) {
                arr = parsed;
            }
        } catch (Exception ignore) {
            // 家具 JSON 可能为空或格式不标准，按 designerJson 再兜一次
        }
        if (arr == null) {
            try {
                JsonNode parsed = MAPPER.readTree(nvl(fp.getDesignerJson(), ""));
                if (parsed != null && parsed.has("furniture") && parsed.get("furniture").isArray()) {
                    arr = parsed.get("furniture");
                }
            } catch (Exception ignore) {
                // 没有家具数据就返回 0
            }
        }
        return arr == null ? 0 : arr.size();
    }

    /** 域的中文名，与前端 domainLabel 保持一致 */
    private static String domainLabel(String domain) {
        if (!hasText(domain)) {
            return "其他";
        }
        switch (domain.trim().toLowerCase(Locale.ROOT)) {
            case "light": return "灯光";
            case "switch": return "开关";
            case "cover": return "窗帘";
            case "climate": return "空调";
            case "media_player": return "影音";
            case "sensor":
            case "binary_sensor": return "传感器";
            case "fan": return "新风";
            case "lock": return "门锁";
            case "camera": return "摄像";
            case "vacuum": return "扫地机";
            case "humidifier": return "加湿";
            case "water_heater": return "热水器";
            default: return domain.trim();
        }
    }

    private static String areaText(BigDecimal area) {
        return area == null ? "—" : stripZeros(area) + " ㎡";
    }

    private static String stripZeros(BigDecimal value) {
        BigDecimal v = value.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        return v.toPlainString();
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static String nvl(String s, String fallback) {
        return hasText(s) ? s : fallback;
    }

    private static String firstText(String a, String b, String fallback) {
        if (hasText(a)) {
            return a;
        }
        return hasText(b) ? b : fallback;
    }

    private static int ia(Integer i) {
        return i == null ? 0 : i;
    }

    // ==================== 3D 效果图：取地址 / 下载 / 嵌入 ====================

    /**
     * 挑一张用于第 3 页的效果图地址
     *
     * <p>回退链与前端 {@code plan-deck/index.html} 的 planImage 完全一致：
     * 亮色渲染图 → 暗色渲染图 → 户型底图，按楼层顺序取第一张有值的。
     * 两端同一字段、同一优先级，客户在 HTML 里看到的图和 PPT 里才是同一张；
     * 若这里另起一套规则，客户当场对比就会发现「册子里的图不是页面上的图」。
     */
    private static String pickRenderImageUrl(List<PlanDesignerRespVO.FloorplanVO> floors,
                                             PlanSharePublicRespVO data) {
        for (PlanDesignerRespVO.FloorplanVO fp : floors) {
            if (fp == null) {
                continue;
            }
            String url = firstNonBlank(fp.getRenderImageLight(), fp.getRenderImageDark(), fp.getImageUrl());
            if (url != null) {
                return url;
            }
        }
        // 兜底：方案 VO 没图，但交付册的户型页有（doc 由 assembler 单独装配，来源可能不同）
        if (data != null && data.getDoc() != null && data.getDoc().getPages() != null) {
            for (PlanDocRespVO.PageVO page : data.getDoc().getPages()) {
                if (page == null || page.getFloorplan() == null) {
                    continue;
                }
                PlanDocRespVO.FloorplanVO fp = page.getFloorplan();
                String url = firstNonBlank(fp.getRenderImageLight(), fp.getRenderImageDark(), fp.getImageUrl());
                if (url != null) {
                    return url;
                }
            }
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (hasText(v)) {
                return v.trim();
            }
        }
        return null;
    }

    /**
     * 取图片字节：data URI 直接解码，http(s) / 相对路径走受限下载
     *
     * <p><b>任何失败都只 warn 并返回 null，由调用方退回纯文字版式。</b>
     * 为什么不抛异常：图片只是第 3 页的点缀，图床超时 / 404 / 图太大 / 域名没配
     * 都不该让整本册子导不出来。导出接口一抛错，客户拿到的是「下载失败」，
     * 连户型、设备、场景这些真正的交付内容也一起没了 —— 少一张图的损失远小于此。
     */
    private byte[] loadRenderImage(String rawUrl) {
        if (!hasText(rawUrl)) {
            return null;
        }
        String url = rawUrl.trim();
        // key 用「哈希 + 长度」而不是整串 URL：data: URI 本身就是几 MB 的字符串，
        // 拿它当 key 会让 4 条缓存常驻十几 MB 字符串，小堆机器上纯属浪费。
        String cacheKey = Integer.toHexString(url.hashCode()) + ":" + url.length();
        byte[] cached = IMAGE_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        byte[] bytes;
        try {
            if (url.regionMatches(true, 0, "data:image/", 0, 11)) {
                bytes = decodeDataUri(url);
            } else if (url.startsWith("/") || url.startsWith("http://") || url.startsWith("https://")) {
                bytes = fetchImage(url);
            } else {
                // file: / ftp: / javascript: 等一律不认，避免把服务器本地文件读进客户册子
                log.warn("[pptx] 3D 效果图地址协议不受支持，已跳过：{}", shortUrl(url));
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[pptx] 3D 效果图下载被中断，退回纯文字版式：{}", shortUrl(url));
            return null;
        } catch (Exception e) {
            log.warn("[pptx] 3D 效果图获取失败，退回纯文字版式：{}（{}）", shortUrl(url), e.getMessage());
            return null;
        }
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        if (bytes.length > MAX_IMAGE_BYTES) {
            log.warn("[pptx] 3D 效果图超过 {}KB，已跳过：{}", MAX_IMAGE_BYTES / 1024, shortUrl(url));
            return null;
        }
        if (sniffPictureType(bytes) == null) {
            // 只认 POI 能写的四种格式：WebP/SVG 直接塞进 pptx 会得到一个打不开的图占位
            log.warn("[pptx] 3D 效果图不是 PNG/JPEG/GIF/BMP，已跳过：{}", shortUrl(url));
            return null;
        }
        if (bytes.length <= IMAGE_CACHE_MAX_BYTES) {
            IMAGE_CACHE.put(cacheKey, bytes);
        }
        return bytes;
    }

    /** 解 {@code data:image/png;base64,xxxx}；便于以后不上图床、直接把渲染结果塞字段 */
    private static byte[] decodeDataUri(String uri) {
        int comma = uri.indexOf(',');
        if (comma < 0 || !uri.substring(0, comma).toLowerCase(Locale.ROOT).contains(";base64")) {
            throw new IllegalArgumentException("data URI 不是 base64 编码");
        }
        String payload = uri.substring(comma + 1);
        // 先按字符长度粗筛：4MB 的图 base64 后约 5.4MB，别为超限数据先解一遍
        if (payload.length() > (MAX_IMAGE_BYTES / 3 + 1) * 4) {
            throw new IllegalArgumentException("data URI 超过 " + (MAX_IMAGE_BYTES / 1024) + "KB");
        }
        return Base64.getMimeDecoder().decode(payload);
    }

    /**
     * 受限 HTTP 下载（3 秒超时 / 最大 4MB / 最多 3 跳且每跳校验域名）
     *
     * <p>重定向必须自己跟：HttpClient 若开着自动重定向，校验只发生在第一跳，
     * 一个 302 就能把请求带到内网地址。这里每一跳都调用 {@link #checkFetchTarget}。
     */
    private byte[] fetchImage(String rawUrl) throws IOException, InterruptedException {
        URI uri = resolveImageUri(rawUrl);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            checkFetchTarget(uri);
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(IMAGE_TIMEOUT)
                    .header("Accept", "image/png,image/jpeg,image/gif,image/bmp;q=0.9,*/*;q=0.5")
                    .header("User-Agent", "yudao-plan-pptx/1.0")
                    .GET()
                    .build();
            /*
             * 用 ofByteArray + orTimeout，而不是 ofInputStream + 自己逐块读。
             * HttpRequest.timeout 只覆盖到「响应头到达」，body 的阻塞读没有任何时间窗：
             * 图床半开连接时 read() 会一直卡住，PPTX_GATE 的 2 个许可被占满后，
             * 之后所有导出都返回 429，直到进程重启。orTimeout 把「连接+头+body」一起限时。
             */
            HttpResponse<byte[]> response;
            try {
                response = IMAGE_HTTP
                        .sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                        .orTimeout(IMAGE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                        .join();
            } catch (CompletionException e) {
                throw new IOException("图片下载超时或失败：" + e.getMessage());
            }
            int code = response.statusCode();
            if (code >= 300 && code < 400) {
                String location = response.headers().firstValue("Location").orElse(null);
                if (!hasText(location)) {
                    throw new IOException("重定向缺少 Location");
                }
                uri = uri.resolve(location.trim());
                continue;
            }
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            String contentType = response.headers().firstValue("Content-Type")
                    .orElse("").toLowerCase(Locale.ROOT);
            if (!contentType.startsWith("image/")) {
                throw new IOException("Content-Type 不是图片：" + contentType);
            }
            // 先看声明长度，避免为一个超限文件把几 MB 读进堆里
            long declared = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (declared > MAX_IMAGE_BYTES) {
                throw new IOException("图片超过 " + (MAX_IMAGE_BYTES / 1024) + "KB");
            }
            byte[] body = response.body();
            if (body == null || body.length == 0) {
                throw new IOException("图片为空");
            }
            if (body.length > MAX_IMAGE_BYTES) {
                throw new IOException("图片超过 " + (MAX_IMAGE_BYTES / 1024) + "KB");
            }
            return body;
        }
        throw new IOException("重定向超过 " + MAX_REDIRECTS + " 次");
    }

    /** 相对路径用 {@code yudao.web-url} 拼绝对地址；没配就不下载（宁缺图也不猜域名） */
    private URI resolveImageUri(String rawUrl) throws IOException {
        if (!rawUrl.startsWith("/")) {
            return URI.create(rawUrl);
        }
        if (!hasText(webUrl)) {
            throw new IOException("图片是相对路径，但未配置 yudao.web-url");
        }
        String base = webUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return URI.create(base + rawUrl);
    }

    private void checkFetchTarget(URI uri) throws IOException {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IOException("只允许 http(s)：" + uri.getScheme());
        }
        String host = uri.getHost();
        if (host == null || !allowedHosts().contains(host.toLowerCase(Locale.ROOT))) {
            throw new IOException("图片域名不在自有域名白名单内：" + host);
        }
    }

    /** 白名单 = 配置的 image-hosts + {@code yudao.web-url} 的 host，避免两处配置不一致 */
    private Set<String> allowedHosts() {
        Set<String> hosts = new LinkedHashSet<>();
        for (String part : nvl(imageHosts, "").split(",")) {
            if (hasText(part)) {
                hosts.add(part.trim().toLowerCase(Locale.ROOT));
            }
        }
        if (hasText(webUrl)) {
            try {
                String host = URI.create(webUrl.trim()).getHost();
                if (host != null) {
                    hosts.add(host.toLowerCase(Locale.ROOT));
                }
            } catch (RuntimeException ignore) {
                // web-url 写错不影响白名单里已配的域名
            }
        }
        return hosts;
    }


    /** 按文件头判类型，不信 Content-Type 也不信扩展名 */
    private static PictureData.PictureType sniffPictureType(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return PictureData.PictureType.PNG;
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) {
            return PictureData.PictureType.JPEG;
        }
        if (b.length >= 4 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') {
            return PictureData.PictureType.GIF;
        }
        if (b.length >= 2 && b[0] == 'B' && b[1] == 'M') {
            return PictureData.PictureType.BMP;
        }
        return null;
    }

    /**
     * 有界解码：先只读文件头拿宽高，超过 {@link #MAX_IMAGE_PIXELS} 直接拒绝，再真正解码。
     *
     * <p>为什么不用 {@code ImageIO.read}：它按图片声明的宽高一次性分配像素缓冲，
     * 上传端传多大就敢分多大。这里用 reader 先读 header（不分配像素），再做尺寸判断。
     *
     * @return null 表示不可读或超过像素上限，调用方退回纯文字版式
     */
    private static BufferedImage decodeBounded(byte[] bytes) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (iis == null) {
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                long w = reader.getWidth(0);
                long h = reader.getHeight(0);
                if (w <= 0 || h <= 0) {
                    return null;
                }
                if (w * h > MAX_IMAGE_PIXELS) {
                    log.warn("[pptx] 效果图 {}x{}（{} 万像素）超过 {} 万像素上限，退回纯文字版式",
                            w, h, w * h / 10000, MAX_IMAGE_PIXELS / 10000);
                    return null;
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    /**
     * 把图等比缩放后贴到第 3 页左侧（5.4M × 3.375M EMU 的 16:9 框内居中）
     *
     * <p>用 ImageIO 先读真实尺寸再算缩放比，不直接拉满框：
     * 渲染图常见 3:2 / 4:3 / 21:9，硬拉成 16:9 会把房间比例压变形，
     * 客户一眼就能看出「这不是我家」。
     *
     * @return true=已贴图；false=图不可读，调用方应退回纯文字版式
     */
    private static boolean drawRenderImage(XSLFSlide slide, byte[] bytes) {
        PictureData.PictureType type = sniffPictureType(bytes);
        if (type == null) {
            return false;
        }
        BufferedImage image;
        try {
            image = decodeBounded(bytes);
        } catch (IOException e) {
            log.warn("[pptx] 3D 效果图解码失败，退回纯文字版式：{}", e.getMessage());
            return false;
        }
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            log.warn("[pptx] 3D 效果图尺寸不可读，退回纯文字版式");
            return false;
        }
        double boxX = 720000;
        double boxY = 1900000;
        double boxW = 5400000;
        double boxH = 3375000;
        double scale = Math.min(boxW / image.getWidth(), boxH / image.getHeight());
        double w = image.getWidth() * scale;
        double h = image.getHeight() * scale;
        double ix = boxX + (boxW - w) / 2;
        double iy = boxY + (boxH - h) / 2;
        XSLFPictureData picture = slide.getSlideShow().addPicture(bytes, type);
        XSLFPictureShape shape = slide.createPicture(picture);
        shape.setAnchor(rectEmu(ix, iy, w, h));
        // 细边框：a 写的 8px 在 PPT 里约 6pt，压在 425pt 宽的图上会盖掉一圈画面，
        // 取 3pt（≈4px）既看得出轮廓又不吃图。框要比图外扩一点，否则线压在图边上像被裁掉。
        double pad = 60000;
        addRect(slide, ix - pad, iy - pad, w + pad * 2, h + pad * 2, null, C_NORD_BLUE, 3.0);
        return true;
    }

    /**
     * 封面右侧满高出血图（只在有渲染图时调用）
     *
     * <p>用 max 而不是 min 算缩放：min 会留白（深底上一块"贴上去"的图），
     * max 是"铺满后裁掉多余部分"，等于网页里的 object-fit: cover，视觉上才是满版。
     * 超出页面的部分渲染时会自动被裁掉，不会撑大画布。
     *
     * @return true=已贴图；false=图不可读，封面退回纯文字（左文满宽）
     */
    private static boolean drawCoverImage(XSLFSlide slide, byte[] bytes) {
        PictureData.PictureType type = sniffPictureType(bytes);
        if (type == null) {
            return false;
        }
        BufferedImage image;
        try {
            image = decodeBounded(bytes);
        } catch (IOException e) {
            log.warn("[pptx] 封面出血图解码失败，退回纯文字版式：{}", e.getMessage());
            return false;
        }
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return false;
        }
        double boxX = 6300000;
        double boxW = 12192000 - boxX;
        double boxH = 6858000;
        double scale = Math.max(boxW / image.getWidth(), boxH / image.getHeight());
        double w = image.getWidth() * scale;
        double h = image.getHeight() * scale;
        XSLFPictureData picture = slide.getSlideShow().addPicture(bytes, type);
        XSLFPictureShape shape = slide.createPicture(picture);
        // 锚点钉在左上角（不是居中）：居中会让超出的那一半往左溢出，
        // 直接压到文字栏上（自检第一版就是这样，页码和统计行全糊在图片上）。
        // 钉在左上角后，多出来的部分只会向右/向下溢出，被页面边缘裁掉，等价于 object-fit: cover 右裁。
        shape.setAnchor(rectEmu(boxX, 0, w, h));
        // 图片左缘一根 1pt 冷色竖线：深色图和深底交界处容易糊在一起，这根线定住分栏
        addRect(slide, boxX, 0, 12700, boxH, C_NORD_BLUE, null, 0);
        return true;
    }

    /** 日志里不放完整地址：data URI 可能几百 KB，打出来会把日志撑爆 */
    private static String shortUrl(String url) {
        return url.length() <= 160 ? url : url.substring(0, 160) + "…";
    }

    // ==================== 内部模型 ====================

    private static final class DeckModel {
        private String planName;
        private String customer;
        private String planId;
        private String token;
        /** 3D 页展示的演示地址（配了 yudao.web-url 是绝对地址，否则相对路径） */
        private String viewerUrl;
        /** 第 3 页效果图地址（可能为 data: URI，只用于取图与缓存指纹） */
        private String renderImageUrl;
        /** 已取到的图片字节；null = 该页退回纯文字版式 */
        private byte[] renderImage;
        /** 第 3 页图片是否来自前端实时 3D 快照 */
        private boolean snapshot;
        private int roomCount;
        private int furnitureTotal;
        private BigDecimal areaTotal;
        private boolean areaEstimated;
        private int floorCount;
        private final List<RoomRow> rooms = new ArrayList<>();
        private List<RoomRow> areaTop = Collections.emptyList();
        private final List<DeviceRow> devices = new ArrayList<>();
        private int boundCount;
        private final List<SceneRow> scenes = new ArrayList<>();
    }

    private static final class RoomRow {
        private String rawName;
        private String label;
        private String floor;
        private BigDecimal areaValue;
        private int furn;
        private int devices;

        private String areaText() {
            return PlanSharePptxService.areaText(areaValue);
        }
    }

    private static final class DeviceRow {
        private String name;
        private String type;
        private String domain;
        private String room;
        private int qty;
    }

    private static final class SceneRow {
        private String name;
        private int count;
        private String summary;
    }
}
