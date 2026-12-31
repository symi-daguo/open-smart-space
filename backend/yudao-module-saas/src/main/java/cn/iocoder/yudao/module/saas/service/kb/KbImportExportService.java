/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbImportRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbDocumentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbChunkMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbDocumentMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.KB_DOC_UPLOAD_EMPTY;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.KB_IMPORT_TOO_MANY_DOCS;

/**
 * 知识库导入 / 导出（JSONL / NDJSON）
 *
 * <h3>为什么是「一行一条 JSON」而不是一个大 JSON 数组</h3>
 * 一个 500 页手册的知识库有几千条分块，整包序列化要先在内存里拼出一个几十 MB 的字符串，
 * 导出 OOM 一次就把服务拖垮（目标机 4G）。JSONL 可以边查边写、边读边解析，
 * 内存占用与数据量无关；顺带还能用 {@code grep} / {@code wc -l} 直接检查文件。
 *
 * <h3>为什么导出不含向量</h3>
 * 一条 1024 维 float 序列化后约 12KB，1000 条就是 12MB —— 体积是正文的几十倍；
 * 而且向量与 embedding 模型强绑定，换个模型导过去就是一堆垃圾（不同模型空间不可比）。
 * 正确做法是只带正文，导入时重新向量化。
 *
 * <h3>为什么导入的幂等键是 (tenant_id, brand_id, name)</h3>
 * 与业务上「同一品牌下文档名唯一」的直觉一致，也和 uk 索引同构。
 * 已存在就跳过而不是覆盖：覆盖意味着要把旧分块删掉重算，导入这种批量操作里
 * 「悄悄改掉人家现有数据」比「跳过并告诉我」危险得多。
 */
@Slf4j
@Service
public class KbImportExportService {

    /** 导出/导入分块时单页查询条数与单条 INSERT 的条数 */
    private static final int BATCH = 500;

    /**
     * 单次导入最多几份文档。
     *
     * 导入是同步做向量化的（要返回精确统计），一份 300 页手册约 40 秒，
     * 50 份已经是「网关超时前能跑完」的上限量级。超过就直接拒，不要跑一半超时 ——
     * 那时前端只看到 502，根本不知道已经写进去多少、要不要重导。
     */
    private static final int MAX_IMPORT_DOCS = 50;

    /**
     * 单份文档最多导入多少分块。
     *
     * 正常切块下 2000 块 ≈ 90 万字（约 300 页手册），超过说明文件畸形（比如整本没标点的长文）。
     * 这里截断而不是拒整份：能进来的部分是有效的，截断情况会在 messages 里明确写出来。
     */
    private static final int MAX_CHUNKS_PER_DOC = 2000;

    /** embedding 单批条数（DashScope 上限 10）。分批调用是为了能打「跑到第几批」的日志 */
    private static final int EMBED_BATCH = 10;

    /** 单条 error_msg 落库截断（列是 varchar(500)） */
    private static final int ERROR_MSG_MAX = 500;

    private static final String TYPE_DOCUMENT = "document";
    private static final String TYPE_CHUNK = "chunk";

    @Resource
    private KbDocumentMapper kbDocumentMapper;

    @Resource
    private KbChunkMapper kbChunkMapper;

    @Resource
    private KbEmbeddingClient kbEmbeddingClient;

    @Resource
    private KbIndexService kbIndexService;

    @Resource
    private FileMapper infraFileMapper;

    // ==================== 导出 ====================

    /**
     * 导出当前租户的全部文档与分块
     *
     * 直接写调用方给的 OutputStream（Controller 传 response.getOutputStream()），
     * 不返回 byte[]、不落临时文件 —— 数据量与内存解耦。
     * 每处理完一份文档 flush 一次：用户看到的下载进度才是「真的在动」，
     * 也让「导到一半刷新页面」至少拿到前面完整的部分。
     */
    public void export(OutputStream out) throws IOException {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));

        List<KbDocumentDO> docs = kbDocumentMapper.selectList(new LambdaQueryWrapper<KbDocumentDO>()
                .eq(KbDocumentDO::getTenantId, tenantId)
                .orderByAsc(KbDocumentDO::getId));

        for (KbDocumentDO doc : docs) {
            Map<String, Object> docLine = new LinkedHashMap<>();
            docLine.put("type", TYPE_DOCUMENT);
            docLine.put("name", doc.getName());
            docLine.put("fileUrl", doc.getFileUrl());
            docLine.put("fileType", doc.getFileType());
            docLine.put("brandId", doc.getBrandId());
            writer.write(JsonUtils.toJsonString(docLine));
            writer.write('\n');

            int offset = 0;
            while (true) {
                List<KbChunkDO> chunks = kbChunkMapper.selectList(new LambdaQueryWrapper<KbChunkDO>()
                        .select(KbChunkDO::getDocId, KbChunkDO::getChunkIndex, KbChunkDO::getContent,
                                KbChunkDO::getHeadingPath, KbChunkDO::getCharCount)
                        .eq(KbChunkDO::getTenantId, tenantId)
                        .eq(KbChunkDO::getDocId, doc.getId())
                        .orderByAsc(KbChunkDO::getChunkIndex)
                        .last("LIMIT " + BATCH + " OFFSET " + offset));
                if (chunks.isEmpty()) {
                    break;
                }
                for (KbChunkDO chunk : chunks) {
                    Map<String, Object> chunkLine = new LinkedHashMap<>();
                    chunkLine.put("type", TYPE_CHUNK);
                    chunkLine.put("docName", doc.getName());
                    chunkLine.put("chunkIndex", chunk.getChunkIndex());
                    chunkLine.put("content", chunk.getContent());
                    chunkLine.put("headingPath", chunk.getHeadingPath());
                    writer.write(JsonUtils.toJsonString(chunkLine));
                    writer.write('\n');
                }
                if (chunks.size() < BATCH) {
                    break;
                }
                offset += BATCH;
            }
            writer.flush();
        }
        writer.flush();
        log.info("[export][tenantId({}) 导出 {} 份文档]", tenantId, docs.size());
    }

    // ==================== 导入 ====================

    /**
     * 从 JSONL 导入
     *
     * 注意：分块重新向量化是**同步**做的 —— 要返回精确的 imported/skipped/failed 统计，
     * 异步化就只能返回「已提交」。知识库导入是低频的初始化/迁移操作，慢一点可以接受。
     */
    public KbImportRespVO importJsonl(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw exception(KB_DOC_UPLOAD_EMPTY);
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();

        List<Map<String, Object>> docLines = new ArrayList<>();
        Map<String, List<Map<String, Object>>> chunkLines = new LinkedHashMap<>();

        int malformed = 0;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String text = line.strip();
                if (text.isEmpty() || text.startsWith("#")) {
                    continue;
                }
                Map<String, Object> node;
                try {
                    node = JsonUtils.parseObject(text, Map.class);
                } catch (Exception e) {
                    malformed++;
                    continue;
                }
                if (node == null) {
                    malformed++;
                    continue;
                }
                String type = StrUtil.nullToEmpty(str(node.get("type")));
                if (TYPE_DOCUMENT.equals(type)) {
                    docLines.add(node);
                } else if (TYPE_CHUNK.equals(type)) {
                    String docName = str(node.get("docName"));
                    if (StrUtil.isBlank(docName)) {
                        malformed++;
                        continue;
                    }
                    chunkLines.computeIfAbsent(docName, k -> new ArrayList<>()).add(node);
                } else {
                    malformed++;
                }
            }
        } catch (IOException e) {
            log.error("[importJsonl][读文件失败 tenantId({})]", tenantId, e);
            throw exception(KB_DOC_UPLOAD_EMPTY);
        }

        KbImportRespVO resp = new KbImportRespVO();
        resp.setTotal(docLines.size());
        resp.setImported(0);
        resp.setSkipped(0);
        resp.setFailed(0);
        if (malformed > 0) {
            resp.getMessages().add("有 " + malformed + " 行不是合法的 document/chunk JSON，已忽略");
        }
        // 闸门放在解析之后、落库之前：先拒，再写，避免「写了一半才发现超限」
        if (docLines.size() > MAX_IMPORT_DOCS) {
            throw exception(KB_IMPORT_TOO_MANY_DOCS, MAX_IMPORT_DOCS, docLines.size());
        }

        Set<String> seenNames = new LinkedHashSet<>();
        for (Map<String, Object> docLine : docLines) {
            String name = str(docLine.get("name"));
            if (StrUtil.isBlank(name)) {
                resp.setFailed(resp.getFailed() + 1);
                resp.getMessages().add("有一条 document 记录缺少 name，已跳过");
                continue;
            }
            if (!seenNames.add(name)) {
                resp.setSkipped(resp.getSkipped() + 1);
                resp.getMessages().add(name + "：文件内重复出现，已跳过");
                continue;
            }
            Long brandId = toLong(docLine.get("brandId"));
            if (existsByName(tenantId, brandId, name)) {
                resp.setSkipped(resp.getSkipped() + 1);
                resp.getMessages().add(name + "：同名文档已存在，已跳过（不覆盖）");
                continue;
            }

            String fileUrl = str(docLine.get("fileUrl"));
            String fileType = StrUtil.isBlank(str(docLine.get("fileType")))
                    ? extension(name) : str(docLine.get("fileType"));
            // 只有「源文件在本机存储里查得到」才允许走「重新解析文件」这条路。
            // 跨环境导入时 fileUrl 往往只是原环境的相对地址，在本环境是死链。
            boolean fileExists = StrUtil.isNotBlank(fileUrl) && infraFileMapper.selectByUrl(fileUrl) != null;

            List<Map<String, Object>> chunks = chunkLines.getOrDefault(name, List.of());
            KbDocumentDO doc = buildDocument(tenantId, brandId, name, fileUrl, fileType);
            if (chunks.isEmpty() && !fileExists) {
                // 既不带上分块、文件也不在：落库但明确标记失败，不要静默成功
                doc.setStatus(4);
                doc.setErrorMsg("源文件缺失，需重新上传");
                kbDocumentMapper.insert(doc);
                resp.setImported(resp.getImported() + 1);
                resp.getMessages().add(name + "：源文件缺失，已入库但标记为失败，需重新上传文件");
                continue;
            }

            if (!chunks.isEmpty()) {
                doc.setStatus(2);
                kbDocumentMapper.insert(doc);
                importChunks(tenantId, doc, chunks, resp, fileExists);
            } else {
                // 没有分块行但文件在：交给异步建库从头解析（等价于重新上传）
                doc.setStatus(0);
                kbDocumentMapper.insert(doc);
                kbIndexService.indexAsync(tenantId, doc.getId());
                resp.setImported(resp.getImported() + 1);
                resp.getMessages().add(name + "：已入库，正在后台解析建库");
            }
        }

        log.info("[importJsonl][tenantId({}) total({}) imported({}) skipped({}) failed({})]",
                tenantId, resp.getTotal(), resp.getImported(), resp.getSkipped(), resp.getFailed());
        return resp;
    }

    private void importChunks(Long tenantId, KbDocumentDO doc, List<Map<String, Object>> chunks,
                              KbImportRespVO resp, boolean fileExists) {
        try {
            // 畸形文档（比如整本没有标点的长文）能切出几万块，一份就能把整次导入拖死。
            // 截断而不是拒整份：前面那些块是有效的，截断事实会写进 messages。
            boolean truncated = chunks.size() > MAX_CHUNKS_PER_DOC;
            List<Map<String, Object>> effective = truncated
                    ? chunks.subList(0, MAX_CHUNKS_PER_DOC) : chunks;

            List<String> inputs = new ArrayList<>(effective.size());
            List<KbChunkDO> rows = new ArrayList<>(effective.size());
            int charCount = 0;
            int index = 0;
            for (Map<String, Object> line : effective) {
                String content = str(line.get("content"));
                if (StrUtil.isBlank(content)) {
                    continue;
                }
                String headingPath = str(line.get("headingPath"));
                Integer chunkIndex = line.get("chunkIndex") instanceof Number n ? n.intValue() : index;

                KbChunkDO chunk = new KbChunkDO();
                // insertBatch 不经过 MP 主键填充，雪花必须自己给
                chunk.setId(IdWorker.getId());
                chunk.setTenantId(tenantId);
                chunk.setBrandId(doc.getBrandId());
                chunk.setDocId(doc.getId());
                chunk.setChunkIndex(chunkIndex);
                chunk.setContent(content);
                chunk.setHeadingPath(headingPath);
                chunk.setCharCount(content.length());
                rows.add(chunk);
                // 导出不带向量，这里按「章节前缀 + 正文」重新算一遍，与建库时的口径一致
                inputs.add(KbTextSplitter.embeddingInput(headingPath, content));
                charCount += content.length();
                index++;
            }
            if (rows.isEmpty()) {
                markFailed(tenantId, doc.getId(), "导入的分块全为空正文");
                resp.setFailed(resp.getFailed() + 1);
                resp.getMessages().add(doc.getName() + "：分块内容为空，导入失败");
                return;
            }

            // 按 10 条一批调 embedding，并逐批打日志：
            // 导入同步执行，一旦网关超时，前端只会看到 502，
            // 运维靠这行日志能判断「跑到第几批」，而不是两眼一抹黑地整包重跑。
            int totalBatches = (rows.size() + EMBED_BATCH - 1) / EMBED_BATCH;
            for (int from = 0; from < rows.size(); from += EMBED_BATCH) {
                int to = Math.min(from + EMBED_BATCH, rows.size());
                int batchNo = from / EMBED_BATCH + 1;
                // querySide=false：导入也是建库，MiniMax 必须用 type=db 才能和检索侧同空间
                List<float[]> vectors = kbEmbeddingClient.embedBatch(tenantId, inputs.subList(from, to), false);
                if (vectors.size() != to - from) {
                    throw new IllegalStateException("向量数量不符（期望 " + (to - from)
                            + "，实际 " + vectors.size() + "）");
                }
                for (int i = 0; i < vectors.size(); i++) {
                    rows.get(from + i).setEmbedding(vectors.get(i));
                }
                log.info("[kb-import] doc={} batch={}/{}", doc.getName(), batchNo, totalBatches);
            }
            for (int from = 0; from < rows.size(); from += BATCH) {
                int to = Math.min(from + BATCH, rows.size());
                kbChunkMapper.insertBatch(rows.subList(from, to));
            }

            kbDocumentMapper.update(null, new LambdaUpdateWrapper<KbDocumentDO>()
                    .eq(KbDocumentDO::getId, doc.getId())
                    .set(KbDocumentDO::getStatus, 3)
                    .set(KbDocumentDO::getChunkCount, rows.size())
                    .set(KbDocumentDO::getCharCount, charCount)
                    .set(KbDocumentDO::getErrorMsg, null)
                    .set(KbDocumentDO::getUpdateTime, LocalDateTime.now()));

            resp.setImported(resp.getImported() + 1);
            if (truncated) {
                resp.getMessages().add(doc.getName() + "：分块超过 " + MAX_CHUNKS_PER_DOC
                        + " 块，已截断（源文件共 " + chunks.size() + " 块）");
            }
            if (fileExists) {
                resp.getMessages().add(doc.getName() + "：导入 " + rows.size() + " 个分块（已重新向量化）");
            } else {
                resp.getMessages().add(doc.getName() + "：导入 " + rows.size()
                        + " 个分块（源文件在本环境不存在，可检索但重建索引需重新上传文件）");
            }
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.error("[importChunks][tenantId({}) docId({}) 失败: {}]", tenantId, doc.getId(), message);
            markFailed(tenantId, doc.getId(), "分块向量化失败：" + message);
            resp.setFailed(resp.getFailed() + 1);
            resp.getMessages().add(doc.getName() + "：分块向量化失败（" + message + "）");
        }
    }

    // ==================== 内部工具 ====================

    private KbDocumentDO buildDocument(Long tenantId, Long brandId, String name,
                                       String fileUrl, String fileType) {
        KbDocumentDO doc = new KbDocumentDO();
        doc.setId(IdWorker.getId());
        doc.setTenantId(tenantId);
        doc.setBrandId(brandId);
        doc.setName(name);
        doc.setFileUrl(StrUtil.nullToEmpty(fileUrl));
        doc.setFileType(fileType);
        doc.setChunkCount(0);
        doc.setEnabled(1);
        return doc;
    }

    private boolean existsByName(Long tenantId, Long brandId, String name) {
        LambdaQueryWrapper<KbDocumentDO> wrapper = new LambdaQueryWrapper<KbDocumentDO>()
                .eq(KbDocumentDO::getTenantId, tenantId)
                .eq(KbDocumentDO::getName, name)
                .last("LIMIT 1");
        if (brandId == null) {
            wrapper.isNull(KbDocumentDO::getBrandId);
        } else {
            wrapper.eq(KbDocumentDO::getBrandId, brandId);
        }
        return !kbDocumentMapper.selectList(wrapper).isEmpty();
    }

    private void markFailed(Long tenantId, Long docId, String errorMsg) {
        /*
         * 先删残留分块：insertBatch 也是分批写，失败时可能已经落了前几批。
         * 不清理的话这些分块会在「失败文档」名下继续被召回；
         * 即使清理失败，检索侧也会按 status != 3 过滤掉（双保险）。
         */
        try {
            int deleted = kbChunkMapper.deleteByDocId(docId);
            if (deleted > 0) {
                log.warn("[markFailed][tenantId({}) docId({}) 清理残留分块 {} 条]", tenantId, docId, deleted);
            }
        } catch (Exception e) {
            log.error("[markFailed][tenantId({}) docId({}) 清理残留分块失败]", tenantId, docId, e);
        }
        String msg = errorMsg.length() > ERROR_MSG_MAX ? errorMsg.substring(0, ERROR_MSG_MAX) + "…" : errorMsg;
        kbDocumentMapper.update(null, new LambdaUpdateWrapper<KbDocumentDO>()
                .eq(KbDocumentDO::getTenantId, tenantId)
                .eq(KbDocumentDO::getId, docId)
                .set(KbDocumentDO::getStatus, 4)
                .set(KbDocumentDO::getErrorMsg, msg)
                .set(KbDocumentDO::getChunkCount, 0)
                .set(KbDocumentDO::getUpdateTime, LocalDateTime.now()));
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long toLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        String s = StrUtil.nullToEmpty(value == null ? null : String.valueOf(value)).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String extension(String fileName) {
        String name = StrUtil.nullToEmpty(fileName).toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }
}
