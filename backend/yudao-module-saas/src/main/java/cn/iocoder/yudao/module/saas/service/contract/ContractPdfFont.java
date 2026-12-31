/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.PDF_FONT_MISSING;

/**
 * 中文字体的加载与缓存
 *
 * <h3>为什么必须是嵌入的 TrueType（PDType0Font）</h3>
 * PDF 的 14 种标准字体（Helvetica / Times …）只覆盖 WinAnsi 编码，中文写进去会变成
 * 一片方块 —— 不是「显示不全」，是字形根本不存在。所以必须用
 * {@code PDType0Font.load(doc, inputStream, true)} 把字体子集嵌进 PDF：
 * 打印店、微信、法院的电脑上不装 Noto Sans SC 也能正常显示。
 *
 * <h3>为什么不能缓存 PDType0Font 实例</h3>
 * {@code PDType0Font} 是<b>绑定到某一个 PDDocument</b> 的：它持有该文档的字体资源字典，
 * 保存时会把子集化的字节写进那个文档。把它做成 {@code private static volatile PDType0Font}
 * 复用，第一个请求能过，第二个请求要么拿到别的文档的字体对象、要么在 save 时抛
 * 「COSObject has no document」。所以实例不能跨文档缓存。
 *
 * <h3>这里缓存的是什么</h3>
 * 缓存的是<b>字体文件的字节</b>（8.3MB）。每个请求 new 一个 ByteArrayInputStream 去 load，
 * 每次仍然要解析一次字形表（约几十毫秒），但省掉了最贵的那一步：从 classpath / jar 读 8MB。
 * 如果把这一步也省掉，高并发下每次请求都读 8MB，磁盘 IO 与 GC 会先把 CPU 打满
 * —— 这正是需求里点名的那个坑。
 *
 * 想再快一档，可以缓存 {@code TrueTypeFont} 再 {@code PDType0Font.load(doc, ttf, true)}，
 * 但子集化过程会改 TrueTypeFont 内部状态，多线程共享有风险，本次不做。
 */
@Slf4j
public final class ContractPdfFont {

    /** classpath 路径，文件来自 yudao-module-saas/src/main/resources/fonts/（OFL 许可，可商用） */
    /*
     * 必须用 TrueType 轮廓的字体（.ttf）。
     *
     * 原来用的是 NotoSansSC-Regular.otf —— **.otf 是 CFF 轮廓，PDFBox 的
     * PDType0Font.load() 直接抛「True Type fonts using CFF outlines are not supported」**，
     * 也就是说中文合同从来没能生成过 PDF（verify-contract.py 抓到的）。
     * 换 .ttf 才能嵌入子集。
     */
    private static final String FONT_PATH = "fonts/NotoSansSC-Regular.ttf";

    /**
     * 外部字体文件路径（可选，配置项 yudao.contract.pdf-font-path）
     *
     * 为什么留这个口子：中文字体动辄 10~20MB，打进 jar 会显著撑大部署包，
     * 而且字体有各自的授权条款（思源/OFL 可商用，系统字体不可分发）。
     * 部署方可以自己放一个 .ttf（必须是 TrueType 轮廓，不能是 .otf/CFF），
     * 在 yaml 里指个绝对路径即可，不用重新打包。
     */
    private static volatile String externalFontPath;

    /** 字体文件字节缓存：只读一次文件，之后所有请求共用这一份 byte[] */
    private static volatile byte[] cachedFontBytes;

    private ContractPdfFont() {
    }

    /**
     * 取字体字节（双重检查锁，只读一次）
     *
     * 注意返回的是同一个数组，调用方<b>只读不改</b>；每次 load 都包一层新的
     * ByteArrayInputStream —— InputStream 是一次性的，复用同一个流会让第二个文档读到空。
     */
    public static byte[] bytes() {
        byte[] local = cachedFontBytes;
        if (local == null) {
            synchronized (ContractPdfFont.class) {
                local = cachedFontBytes;
                if (local == null) {
                    local = readFontFile();
                    cachedFontBytes = local;
                }
            }
        }
        return local;
    }

    /** 为指定文档加载字体（子集嵌入），调用方负责在文档关闭前使用 */
    public static PDType0Font load(PDDocument doc) throws IOException {
        return PDType0Font.load(doc, new ByteArrayInputStream(bytes()), true);
    }

    /** 字体是否已就绪（启动自检用；没就绪时提示运维，而不是等第一个用户签合同时才报错） */
    public static boolean isAvailable() {
        try {
            bytes();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 由 Spring 注入配置（不注入时退化为只用 classpath 字体） */
    @org.springframework.beans.factory.annotation.Value("${yudao.contract.pdf-font-path:}")
    public void setExternalFontPath(String path) {
        externalFontPath = (path == null || path.isBlank()) ? null : path.trim();
        if (externalFontPath != null) {
            log.info("[ContractPdfFont][使用外部字体 path({})]", externalFontPath);
        }
    }

    private static byte[] readFontFile() {
        // 外部路径优先：部署方放的字体不用打进 jar
        String external = externalFontPath;
        if (external != null) {
            try {
                byte[] content = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(external));
                log.info("[readFontFile][外部字体加载完成 path({}) size({} bytes)]", external, content.length);
                return content;
            } catch (IOException e) {
                // 外部字体读不到就用内置的，不要因为一个配置错就让签署功能整体不可用
                log.warn("[readFontFile][外部字体读取失败，回退内置字体 path({})]", external, e);
            }
        }
        try (InputStream in = new ClassPathResource(FONT_PATH).getInputStream()) {
            byte[] content = in.readAllBytes();
            log.info("[readFontFile][中文字体加载完成 path({}) size({} bytes)]", FONT_PATH, content.length);
            return content;
        } catch (IOException e) {
            log.error("[readFontFile][中文字体读取失败 path({})]", FONT_PATH, e);
            throw exception(PDF_FONT_MISSING);
        }
    }

}
