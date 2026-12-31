/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbDocumentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbChunkMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbDocumentMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 建库编排：文件字节 → 解析 → 切块 → 向量化 → 入库 → 回写状态
 *
 * <h3>为什么整体异步</h3>
 * 一份 300 页的手册：Tika 解析 2~5 秒，切出约 400 块，向量化 40 批 × 1~2 秒 ≈ 40~80 秒，
 * 全量可能超过前端 30 秒超时。上传接口只负责落 kb_document（status=0）并立刻返回，
 * 由这里后台跑完；列表页轮询 status 就能看到进度。
 *
 * <h3>为什么异步方法体必须包 TenantUtils.execute</h3>
 * 这是本模块最容易踩的一处：租户插件按表名拦截 kb_document / kb_chunk / kb_embedding_config，
 * 拼 SQL 时要读 TenantContextHolder。@Async 跑在另一个线程，TransmittableThreadLocal
 * 只在「线程池 + TTL 包装」时才传递，Spring 默认的 SimpleAsyncTaskExecutor 是裸线程，
 * 拿不到上下文 → {@code getRequiredTenantId()} 直接抛 NPE，而且报错信息和业务毫无关系。
 * 所以 tenantId 必须在进入异步之前由调用方传进来，这里用 execute 显式切一次上下文。
 *
 * <h3>为什么「重建」= 先物理删再全量重跑</h3>
 * 切块参数或 embedding 模型改了之后，旧向量与新向量不在同一个空间里，
 * 混着算余弦相似度等于随机排序。物理删除（不是逻辑删除）是刻意的：
 * 逻辑删除会把死向量留在 HNSW 索引里，反复重建后召回率被历史数据稀释。
 * 因为「删 + 建」是幂等的，重复点重建不会产生重复数据。
 */
@Slf4j
@Service
public class KbIndexService {

    /** 单条 INSERT 最多带多少块（与 KbChunkMapper.insertBatch 的约定一致：500 × 10 参数 < PG 上限 65535） */
    private static final int INSERT_SLICE = 500;

    /** error_msg 落库截断长度：列定义允许更长，但列表页展示不了，堆栈更不能落库 */
    private static final int ERROR_MSG_MAX = 500;

    @Resource
    private KbDocumentMapper kbDocumentMapper;

    @Resource
    private KbChunkMapper kbChunkMapper;

    @Resource
    private KbDocumentParser kbDocumentParser;

    @Resource
    private KbTextSplitter kbTextSplitter;

    @Resource
    private KbEmbeddingClient kbEmbeddingClient;

    @Resource
    private KbEmbeddingConfigService kbEmbeddingConfigService;

    @Resource
    private FileMapper infraFileMapper;

    @Resource
    private FileService infraFileService;

    // ==================== 对外入口 ====================

    /** 上传后调用：异步建库 */
    @Async
    public void indexAsync(Long tenantId, Long docId) {
        TenantUtils.execute(tenantId, () -> doIndex(tenantId, docId));
    }

    /** 同步建库（自检脚本 / 单测用，不要放进 HTTP 请求里） */
    public void index(Long tenantId, Long docId) {
        TenantUtils.execute(tenantId, () -> doIndex(tenantId, docId));
    }

    /** 改了切块参数 / 换了 embedding 模型后调用：异步重建 */
    @Async
    public void rebuildAsync(Long tenantId, Long docId) {
        TenantUtils.execute(tenantId, () -> doRebuild(tenantId, docId));
    }

    /** 同步重建 */
    public void rebuild(Long tenantId, Long docId) {
        TenantUtils.execute(tenantId, () -> doRebuild(tenantId, docId));
    }

    private void doRebuild(Long tenantId, Long docId) {
        try {
            int deleted = kbChunkMapper.deleteByDocId(docId);
            log.info("[doRebuild][tenantId({}) docId({}) 清理旧分块 {} 条]", tenantId, docId, deleted);
        } catch (Exception e) {
            // 删不掉就别往下走：继续建会在旧数据上叠加，同一份文档出现两套块
            log.error("[doRebuild][tenantId({}) docId({}) 清理旧分块失败]", tenantId, docId, e);
            updateDocState(docId, 4, null, null, "重建失败：清理旧索引出错");
            return;
        }
        doIndex(tenantId, docId);
    }

    // ==================== 主流程 ====================

    private void doIndex(Long tenantId, Long docId) {
        long start = System.currentTimeMillis();
        KbDocumentDO doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            // 文档在上传后被删了，任务照跑会建出一批无主分块
            log.warn("[doIndex][tenantId({}) docId({}) 文档不存在，跳过]", tenantId, docId);
            return;
        }

        try {
            // 1) 解析中
            updateDocState(docId, 1, null, null, null);

            byte[] bytes = readFile(doc);
            // 展示名可能不带扩展名或带版本点号；解析器按扩展名识别格式，优先以持久化的 fileType 兜底
            String parseName = doc.getName();
            if (doc.getFileType() != null && !doc.getFileType().isBlank()) {
                String suffix = "." + doc.getFileType().toLowerCase();
                if (parseName == null || !parseName.toLowerCase().endsWith(suffix)) {
                    parseName = (parseName == null ? "document" : parseName) + suffix;
                }
            }
            KbDocumentParser.ParsedDoc parsed = kbDocumentParser.parse(bytes, parseName);
            if (kbDocumentParser.isScanned(parsed)) {
                // status=5 与 4 分开：扫描件是「文件本身的问题」，不是系统故障，
                // 提示语要告诉用户「换一份可复制文字的版本」而不是「联系管理员」
                throw exception(KB_DOC_SCAN_UNSUPPORTED);
            }

            // 2) 切块
            List<KbTextSplitter.ChunkDraft> drafts = kbTextSplitter.split(parsed.text(), doc.getName());
            if (drafts.isEmpty()) {
                throw exception(KB_DOC_PARSE_FAILED, "没有切出任何分块（正文可能全是空白）");
            }

            // 3) 向量化中：embedding 未就绪 / 调用失败 / 返回数量不符，都降级关键词模式，
            //    分块正文照写、embedding 置 null，文档仍置为就绪（status=3），不挂错误信息。
            updateDocState(docId, 2, parsed.charCount(), parsed.pageCount(), null);
            List<float[]> vectors = embedForIndex(tenantId, docId, drafts);

            // 4) 入库
            List<KbChunkDO> chunks = buildChunks(tenantId, doc, drafts, vectors);
            insertInSlices(chunks);

            // 5) 就绪：状态与三个统计一起回写，列表页能直接看出「有没有真的入库」
            updateDocState(docId, 3, parsed.charCount(), parsed.pageCount(), null);
            updateChunkCount(docId, chunks.size());

            log.info("[doIndex][tenantId({}) docId({}) name({}) 成功 {} 块 / {} 字 / {} 页，耗时 {}ms]",
                    tenantId, docId, doc.getName(), chunks.size(), parsed.charCount(),
                    parsed.pageCount(), System.currentTimeMillis() - start);
        } catch (Exception e) {
            boolean scanned = isScannedException(e);
            int status = scanned ? 5 : 4;
            String message = errorMessage(e);
            log.error("[doIndex][tenantId({}) docId({}) name({}) 失败 status({})]",
                    tenantId, docId, doc == null ? null : doc.getName(), status, e);
            /*
             * 先清理已经写进去的分块，再回写失败状态。
             *
             * insertInSlices 是分片插入（500 一片）：第 1 片成功、第 2 片失败时，
             * 库里会留下半套分块。只把 status 改成 4 的话，检索侧看不到 status 就会
             * 把这些「失败文档的半截内容」当正常知识召回。清理失败也不能影响状态回写，
             * 检索侧还有 status=3 的兜底（KbRetrieveService#isEnabled）。
             */
            try {
                int deleted = kbChunkMapper.deleteByDocId(docId);
                if (deleted > 0) {
                    log.warn("[doIndex][tenantId({}) docId({}) 失败后清理残留分块 {} 条]", tenantId, docId, deleted);
                }
            } catch (Exception cleanupError) {
                log.error("[doIndex][tenantId({}) docId({}) 清理残留分块失败]", tenantId, docId, cleanupError);
            }
            try {
                updateDocState(docId, status, null, null, message);
                // 失败时把分块数清零：上一次成功留下的数字会让人误以为这次也建好了
                updateChunkCount(docId, 0);
            } catch (Exception updateError) {
                log.error("[doIndex][tenantId({}) docId({}) 回写失败状态也失败了]", tenantId, docId, updateError);
            }
        }
    }

    private void insertInSlices(List<KbChunkDO> chunks) {
        for (int from = 0; from < chunks.size(); from += INSERT_SLICE) {
            int to = Math.min(from + INSERT_SLICE, chunks.size());
            kbChunkMapper.insertBatch(chunks.subList(from, to));
        }
    }

    /**
     * 建库侧向量化，失败降级关键词模式
     *
     * @return 与 drafts 一一对应的向量；返回 null 表示本次不写向量（关键词模式），
     *         分块 embedding 落库为 NULL，检索侧会走词级匹配
     */
    private List<float[]> embedForIndex(Long tenantId, Long docId, List<KbTextSplitter.ChunkDraft> drafts) {
        if (!kbEmbeddingConfigService.isReady(tenantId)) {
            // 配置缺失 / 停用 / 维度不符：直接跳过向量化，不打 embedding 请求
            log.info("[doIndex][embedding 未就绪，关键词模式建库 tenantId({}) docId({}) 块数({})]",
                    tenantId, docId, drafts.size());
            return null;
        }
        List<String> inputs = new ArrayList<>(drafts.size());
        for (KbTextSplitter.ChunkDraft draft : drafts) {
            // 章节前缀只进 embedding 输入，content 仍是纯正文（回答时给用户看正文）
            inputs.add(KbTextSplitter.embeddingInput(draft.headingPath(), draft.content()));
        }
        try {
            // querySide=false：建库侧，MiniMax 对应 type=db；用成 query 会与检索侧不在同一空间
            List<float[]> vectors = kbEmbeddingClient.embedBatch(tenantId, inputs, false);
            if (vectors.size() != drafts.size()) {
                // 返回数量不符：不把半截向量写进库，整批降级关键词模式
                log.warn("[doIndex][embedding 返回数量不符 期望 {} 实际 {}，降级关键词模式 tenantId({}) docId({})]",
                        drafts.size(), vectors.size(), tenantId, docId);
                return null;
            }
            return vectors;
        } catch (Exception e) {
            // 服务不可用 / 超时 / Key 失效等：正文已经切好，丢掉整份文档比退化成关键词检索更糟
            log.warn("[doIndex][embedding 调用失败，降级关键词模式 tenantId({}) docId({}) err({})]",
                    tenantId, docId, rootMessage(e));
            return null;
        }
    }

    /** 组装分块；向量为 null（关键词模式）时 embedding 落库为 NULL，由 mapper/typehandler 安全绑定 */
    private List<KbChunkDO> buildChunks(Long tenantId, KbDocumentDO doc, List<KbTextSplitter.ChunkDraft> drafts,
                                        List<float[]> vectors) {
        List<KbChunkDO> chunks = new ArrayList<>(drafts.size());
        for (int i = 0; i < drafts.size(); i++) {
            KbTextSplitter.ChunkDraft draft = drafts.get(i);
            KbChunkDO chunk = new KbChunkDO();
            // insertBatch 走的是手写 @Insert，不经过 MP 的主键填充，雪花必须自己给
            chunk.setId(IdWorker.getId());
            chunk.setTenantId(tenantId);
            chunk.setBrandId(doc.getBrandId());
            chunk.setDocId(doc.getId());
            chunk.setChunkIndex(draft.chunkIndex());
            chunk.setContent(draft.content());
            chunk.setHeadingPath(draft.headingPath());
            chunk.setCharCount(draft.charCount());
            chunk.setEmbedding(vectors == null ? null : vectors.get(i));
            chunks.add(chunk);
        }
        return chunks;
    }

    // ==================== 文件读取 ====================

    /**
     * 从 infra 的文件存储里取回字节
     *
     * 为什么不用 HttpClient 回环请求自己的 {@code /admin-api/infra/file/{configId}/get/**}：
     *   ① 多一次本机网络往返（大文件要几十 MB）；
     *   ② 那条路径是带租户校验的 HTTP 接口，异步线程里补上下文很别扭；
     *   ③ 存储后端可能是 OSS/MinIO，回环反而绕了一圈外网。
     * 直接走 FileService 拿的是同一份字节，还少一层失败点。
     */
    private byte[] readFile(KbDocumentDO doc) {
        String url = doc.getFileUrl();
        if (StrUtil.isBlank(url)) {
            throw exception(KB_DOC_PARSE_FAILED, "文件地址为空");
        }
        FileDO file = infraFileMapper.selectByUrl(url);
        if (file == null) {
            throw exception(KB_DOC_PARSE_FAILED, "文件不存在：" + url);
        }
        try {
            byte[] content = infraFileService.getFileContent(file.getConfigId(), file.getPath());
            if (content == null || content.length == 0) {
                throw exception(KB_DOC_UPLOAD_EMPTY);
            }
            return content;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("[readFile][读取文件失败 url({}) configId({}) path({})]",
                    url, file.getConfigId(), file.getPath(), e);
            throw exception(KB_DOC_PARSE_FAILED, "读取文件失败：" + rootMessage(e));
        }
    }

    // ==================== 状态回写 ====================

    /**
     * 回写 kb_document 的状态与统计
     *
     * 为什么用 LambdaUpdateWrapper 而不是现成的 updateStatusBatch / updateChunkCount：
     * 那两个方法一个只能改状态、一个只能改块数，而状态流转时需要「状态 + 失败原因 + 统计」
     * 原子地一起改（列表页轮询期间出现「就绪但 chunk_count=0」会让人以为建库没跑）。
     * 也不新增 Mapper 方法：数据层已经封板，这里用 MP 自带的 update(wrapper) 就够了。
     *
     * 注意 errorMsg 用 {@code set} 而不是实体字段：成功时必须把上一次的失败原因**清成 null**，
     * 走实体更新会被 null 跳过，列表上就会挂着旧报错。
     */
    private void updateDocState(Long docId, int status, Integer charCount, Integer pageCount, String errorMsg) {
        LambdaUpdateWrapper<KbDocumentDO> wrapper = new LambdaUpdateWrapper<KbDocumentDO>()
                .eq(KbDocumentDO::getId, docId)
                .set(KbDocumentDO::getStatus, status)
                .set(KbDocumentDO::getErrorMsg, truncate(errorMsg))
                // 实体更新时 MetaObjectHandler 会填 update_time；wrapper 更新不会，手动给
                .set(KbDocumentDO::getUpdateTime, LocalDateTime.now());
        if (charCount != null) {
            wrapper.set(KbDocumentDO::getCharCount, charCount);
        }
        if (pageCount != null && pageCount > 0) {
            wrapper.set(KbDocumentDO::getPageCount, pageCount);
        }
        kbDocumentMapper.update(null, wrapper);
    }

    private void updateChunkCount(Long docId, int chunkCount) {
        kbDocumentMapper.update(null, new LambdaUpdateWrapper<KbDocumentDO>()
                .eq(KbDocumentDO::getId, docId)
                .set(KbDocumentDO::getChunkCount, chunkCount)
                .set(KbDocumentDO::getUpdateTime, LocalDateTime.now()));
    }

    // ==================== 工具 ====================

    private static boolean isScannedException(Throwable e) {
        return e instanceof ServiceException se
                && KB_DOC_SCAN_UNSUPPORTED.getCode().equals(se.getCode());
    }

    /** 失败原因：业务异常用它自己的文案（已经是给用户看的），其它异常取最内层 message */
    private static String errorMessage(Throwable e) {
        if (e instanceof ServiceException se) {
            return se.getMessage();
        }
        return rootMessage(e);
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return StrUtil.blankToDefault(t.getMessage(), t.getClass().getSimpleName());
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > ERROR_MSG_MAX ? s.substring(0, ERROR_MSG_MAX) + "…" : s;
    }
}
