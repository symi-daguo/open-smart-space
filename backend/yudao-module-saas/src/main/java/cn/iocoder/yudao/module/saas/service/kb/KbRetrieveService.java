/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkHit;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbDocumentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbChunkMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbDocumentMapper;
import cn.iocoder.yudao.module.saas.framework.kb.config.KbProperties;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 检索服务：问题 → topK 分块 → 过滤 → 扩片 → 拼成 context
 *
 * <h3>为什么阈值是 0.35、而不是「取 top5 全用」</h3>
 * 中文技术手册里，任何两个段落都在讲「设备 / 安装 / 配置」，余弦相似度天然偏高且分布很窄：
 * 实测无关段落也常在 0.25~0.33，真正相关的在 0.5 以上。取 0.35 是为了把
 * 「沾边但不相关」的那一批挡在 context 外面 —— 宁可让模型说「知识库里没有」，
 * 也不要塞三段不相干的段落让它编（幻觉的成本远高于答不出来）。
 * 真正相关却低于 0.35 的情况很少，而且换个问法通常能召回，所以不为此放宽。
 *
 * <h3>为什么「前后各扩 1 片」，而不是做父子分片</h3>
 * 父子分片（用小块检索、用大块喂模型）效果最好，但要把同一段文字存两份，
 * 4G 内存的机器上存储与建库时间都翻倍。这里用邻居扩展取巧：
 * 命中块 ±1 片一起进 context，同样能补齐「一个步骤被切在两块里」的情况，
 * 存储零增量，代价是 context 多约 2 倍字符（top5 → 约 15 块，仍在 5k token 内）。
 */
@Slf4j
@Service
public class KbRetrieveService {

    /** 扩片时最多带几片，防止配置被误改成 50 把 context 撑爆 */
    private static final int MAX_EXPAND = 3;

    /** 单次 context 字符上限（约 5k token 的中文），超了按排名截断 */
    private static final int MAX_CONTEXT_CHARS = 6000;

    /** kb_document.status = 3 就绪。只有就绪文档的向量才是完整的，才允许被召回 */
    private static final int STATUS_READY = 3;

    /** 检索模式：向量语义检索 */
    private static final String MODE_VECTOR = "vector";
    /** 检索模式：关键词词级匹配（向量通道不可用或未配置时降级） */
    private static final String MODE_KEYWORD = "keyword";
    /** 检索模式：向量与关键词混合召回（向量通道可用时同时合并词级命中） */
    private static final String MODE_HYBRID = "hybrid";

    /** 关键词候选上限：词级 OR 命中面大，先在库里限量捞回，Java 侧再排序取 topK，防扫全表 */
    private static final int KEYWORD_CANDIDATE_LIMIT = 200;

    /** 参与 SQL OR 与打分的 token 上限，避免长问句拼出一长串 OR */
    private static final int MAX_KEYWORD_TOKENS = 8;

    /** 英文/数字连续词 */
    private static final Pattern ALNUM_PATTERN = Pattern.compile("[A-Za-z0-9]+");

    /** 中文连续片段 */
    private static final Pattern CJK_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]+");

    /** 常见中文停用词：单字与无实义虚词，不进 token 集合（数字词如 35 保留） */
    private static final Set<String> KEYWORD_STOP_WORDS = Set.of(
            "的", "了", "和", "是", "在", "我", "你", "他", "她", "它", "我们", "你们", "他们",
            "这", "那", "这个", "那个", "什么", "怎么", "为什么", "如何", "可以", "请问", "一下",
            "一个", "没有", "不", "都", "也", "就", "要", "能", "进行", "相关", "关于", "以及",
            "或者", "但是", "如果", "因为", "所以", "时候", "问题", "里面", "哪些", "多少");

    @Resource
    private KbChunkMapper kbChunkMapper;

    @Resource
    private KbDocumentMapper kbDocumentMapper;

    @Resource
    private KbEmbeddingClient kbEmbeddingClient;

    @Resource
    private KbProperties kbProperties;

    /** 用配置里的默认 topK / threshold */
    public RetrievalResult retrieve(Long tenantId, Long brandId, String query) {
        return retrieve(tenantId, brandId, query, null, null);
    }

    /**
     * 检索
     *
     * @param tenantId  必传
     * @param brandId   可空，空表示不限品牌（只在该品牌的文档与本租户公共文档里召回）
     * @param query     用户问题
     * @param topK      可取条数，空则用 saas.kb.retrieve.top-k（默认 5）
     * @param threshold 相似度阈值，空则用 saas.kb.retrieve.threshold（默认 0.35）
     */
    public RetrievalResult retrieve(Long tenantId, Long brandId, String query,
                                    Integer topK, Double threshold) {
        if (tenantId == null || StrUtil.isBlank(query)) {
            return RetrievalResult.empty();
        }
        int k = topK != null && topK > 0 ? topK : defaultTopK();
        double minScore = threshold != null ? threshold : defaultThreshold();
        int expand = expandCount();

        List<KbChunkHit> vectorHits = vectorSearch(tenantId, brandId, query, k, minScore);
        Map<String, String> sources = new LinkedHashMap<>();
        List<KbChunkHit> hits;
        String mode;
        if (vectorHits == null) {
            // 只有「向量这条路根本走不通」（没配 embedding / 调用失败 / 库里一条向量都没有）
            // 才降级关键词。
            hits = keywordSearch(tenantId, brandId, query, k);
            mode = MODE_KEYWORD;
            if (!hits.isEmpty()) {
                log.info("[retrieve][向量检索不可用，降级关键词命中 {} 条 tenantId({})]", hits.size(), tenantId);
            }
        } else {
            List<KbChunkHit> keywordHits = keywordSearch(tenantId, brandId, query, k);
            if (keywordHits.isEmpty()) {
                hits = vectorHits;
                mode = MODE_VECTOR;
            } else {
                // 混合召回：向量结果优先，词级精确命中补充召回并去重；
                // 仅词级命中没有相似度，score 保持 null，调用方据此判断证据强度。
                LinkedHashMap<String, KbChunkHit> merged = new LinkedHashMap<>();
                for (KbChunkHit hit : vectorHits) {
                    merged.put(key(hit.getDocId(), hit.getChunkIndex()), hit);
                }
                int vectorCount = merged.size();
                int keywordAdded = 0;
                for (KbChunkHit hit : keywordHits) {
                    String k0 = key(hit.getDocId(), hit.getChunkIndex());
                    if (merged.containsKey(k0)) {
                        sources.put(k0, "hybrid");
                    } else if (merged.size() < k) {
                        merged.put(k0, hit);
                        sources.put(k0, "keyword");
                        keywordAdded++;
                    }
                }
                hits = new ArrayList<>(merged.values());
                for (KbChunkHit hit : hits) {
                    sources.putIfAbsent(key(hit.getDocId(), hit.getChunkIndex()), "vector");
                }
                if (keywordAdded == 0 && merged.size() == vectorCount && sources.values().stream().allMatch("vector"::equals)) {
                    mode = MODE_VECTOR;
                } else {
                    mode = MODE_HYBRID;
                }
            }
        }
        if (hits.isEmpty()) {
            return RetrievalResult.empty(mode);
        }

        Map<Long, KbDocumentDO> docs = loadDocs(hits);
        // kb_document.enabled=0 的语义是「停用、不参与检索（但不删数据）」。
        // 分块表里没有 enabled 列（冗余一份只会让两处不一致），所以必须在召回后按文档过滤；
        // 不过滤的话「停用」就变成了纯装饰——数据还在被检索、被塞进 prompt。
        hits = hits.stream()
                .filter(hit -> isEnabled(docs.get(hit.getDocId())))
                .toList();
        if (hits.isEmpty()) {
            return RetrievalResult.empty(mode);
        }

        Map<Long, String> docNames = toDocNames(docs);
        List<KbChunkHit> withNeighbors = expandNeighbors(tenantId, hits, expand);
        String context = buildContext(withNeighbors, docNames);
        return new RetrievalResult(context, toViewModel(hits, docNames, sources), mode);
    }

    // ==================== 向量检索 ====================

    /**
     * 向量检索
     *
     * @return 通过阈值过滤的命中；返回 {@code null} 表示「向量通道不可用」，调用方应降级关键词。
     *         返回空列表表示「通道可用但语义上不相关」，不要再降级。
     */
    private List<KbChunkHit> vectorSearch(Long tenantId, Long brandId, String query,
                                          int topK, double minScore) {
        float[] queryVec;
        try {
            // querySide=true：提问侧，MiniMax 对应 type=query，与建库侧的 db 成对使用
            queryVec = kbEmbeddingClient.embed(tenantId, query, true);
        } catch (Exception e) {
            // 未配置 / Key 失效 / 服务超时都会走到这里。检索是只读路径，
            // 不能把异常抛给前端 —— 降级比报错有用得多。
            log.warn("[vectorSearch][问题向量化失败，降级关键词检索 tenantId({}) err({})]",
                    tenantId, e.getMessage());
            return null;
        }
        if (queryVec == null) {
            return null;
        }
        List<KbChunkHit> raw = kbChunkMapper.knnSearch(tenantId, brandId, queryVec, topK);
        if (raw == null || raw.isEmpty()) {
            // 库是空的（还没建过索引）：关键词还能捞到一点，值得降级
            return null;
        }
        // 阈值在 Java 侧过滤（SQL 里不过滤），这样 topK 的语义保持「最多取 K 条」不变
        List<KbChunkHit> kept = new ArrayList<>();
        for (KbChunkHit hit : raw) {
            if (hit.getScore() != null && hit.getScore() >= minScore) {
                kept.add(hit);
            }
        }
        return kept;
    }

    // ==================== 关键词降级 ====================

    /**
     * 关键词兜底：分词后词级 OR 匹配，Java 侧按命中词数排序取 topK
     *
     * 为什么不再整句 ILIKE：自然问句（如「灯带每几米要补一次电？」）和手册正文
     * （「超过 10 米需从两端供电」）整句字符几乎不重叠，整句匹配必然归零。
     * 切成 2-gram 中文片段 + 英文/数字词后，用 OR 捞回沾边的分块，再在 Java 侧按
     * 「命中几个不同的词 → 词出现总次数 → id」排序，相关性比单句模糊匹配稳得多。
     *
     * 不自己拼 SQL，走 MP 的 LambdaQueryWrapper：租户条件、参数化都在框架里，
     * 比手写 @Select 少一个注入面。LIKE 通配符（% _）先剥掉，避免「完成率 100%」
     * 里的 % 变成通配符把整表捞出来。
     */
    private List<KbChunkHit> keywordSearch(Long tenantId, Long brandId, String query, int topK) {
        List<String> tokens = tokenize(query);
        if (tokens.isEmpty()) {
            return List.of();
        }

        LambdaQueryWrapper<KbChunkDO> wrapper = new LambdaQueryWrapper<KbChunkDO>()
                .select(KbChunkDO::getId, KbChunkDO::getDocId, KbChunkDO::getChunkIndex,
                        KbChunkDO::getContent, KbChunkDO::getHeadingPath, KbChunkDO::getCharCount)
                .eq(KbChunkDO::getTenantId, tenantId)
                .and(w -> {
                    for (int i = 0; i < tokens.size(); i++) {
                        String like = "%" + escapeLike(tokens.get(i)) + "%";
                        if (i == 0) {
                            w.apply("content ILIKE {0}", like);
                        } else {
                            w.or().apply("content ILIKE {0}", like);
                        }
                    }
                });
        if (brandId != null) {
            wrapper.and(w -> w.isNull(KbChunkDO::getBrandId).or().eq(KbChunkDO::getBrandId, brandId));
        }
        // 候选限量：词级 OR 命中面大，捞回 200 条在 Java 侧打分排序，不全表拉内存
        wrapper.last("LIMIT " + KEYWORD_CANDIDATE_LIMIT);
        List<KbChunkDO> chunks = kbChunkMapper.selectList(wrapper);

        List<ScoredChunk> scored = new ArrayList<>(chunks.size());
        for (KbChunkDO chunk : chunks) {
            String content = chunk.getContent();
            if (StrUtil.isBlank(content)) {
                continue;
            }
            String lower = content.toLowerCase(Locale.ROOT);
            int matched = 0;
            int occurrences = 0;
            for (String token : tokens) {
                int count = countOccurrences(lower, token.toLowerCase(Locale.ROOT));
                if (count > 0) {
                    matched++;
                    occurrences += count;
                }
            }
            if (matched == 0) {
                continue;
            }
            scored.add(new ScoredChunk(chunk, matched, occurrences));
        }
        // 命中词数 desc → 总出现次数 desc → id asc（同分取先入库的，结果稳定可复现）
        scored.sort((a, b) -> {
            int c = Integer.compare(b.matched(), a.matched());
            if (c != 0) {
                return c;
            }
            c = Integer.compare(b.occurrences(), a.occurrences());
            if (c != 0) {
                return c;
            }
            return Long.compare(a.chunk().getId(), b.chunk().getId());
        });

        int limit = Math.min(topK, scored.size());
        List<KbChunkHit> hits = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            KbChunkDO chunk = scored.get(i).chunk();
            KbChunkHit hit = new KbChunkHit();
            hit.setId(chunk.getId());
            hit.setDocId(chunk.getDocId());
            hit.setChunkIndex(chunk.getChunkIndex());
            hit.setContent(chunk.getContent());
            hit.setHeadingPath(chunk.getHeadingPath());
            hit.setCharCount(chunk.getCharCount());
            // 关键词检索没有相似度，留 null；前端 `v-if` 判断后不显示分数，
            // 不要编一个假分数（会让用户以为相关性很高）
            hit.setScore(null);
            hits.add(hit);
        }
        return hits;
    }

    /**
     * 问句分词：英文/数字按连续词（长度 ≥2），中文按相邻 2-gram；去重后限量返回
     */
    private static List<String> tokenize(String query) {
        String text = StrUtil.nullToEmpty(query).strip();
        if (text.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        Matcher alnum = ALNUM_PATTERN.matcher(text);
        while (alnum.find()) {
            String word = alnum.group().toLowerCase(Locale.ROOT);
            if (word.length() >= 2 && !KEYWORD_STOP_WORDS.contains(word)) {
                tokens.add(word);
            }
        }
        Matcher cjk = CJK_PATTERN.matcher(text);
        while (cjk.find()) {
            String run = cjk.group();
            for (int i = 0; i < run.length() - 1; i++) {
                String gram = run.substring(i, i + 2);
                if (!KEYWORD_STOP_WORDS.contains(gram)) {
                    tokens.add(gram);
                }
            }
        }
        return tokens.stream().limit(MAX_KEYWORD_TOKENS).toList();
    }

    /** 剥掉 LIKE 通配符，避免 % / _ 被当成匹配模式 */
    private static String escapeLike(String token) {
        return token.replace("%", "").replace("_", "");
    }

    /** 大小写不敏感统计 token 在正文里的出现次数（content 已转小写） */
    private static int countOccurrences(String lowerContent, String token) {
        if (token.isEmpty()) {
            return 0;
        }
        int count = 0;
        int idx = 0;
        while ((idx = lowerContent.indexOf(token, idx)) >= 0) {
            count++;
            idx += token.length();
        }
        return count;
    }

    /** 关键词候选的打分中间结构：命中的不同 token 数 + 这些 token 的总出现次数 */
    private record ScoredChunk(KbChunkDO chunk, int matched, int occurrences) {
    }

    // ==================== 邻居扩展 ====================

    /**
     * 命中块向前后各扩 N 片
     *
     * 一次查一批（docId + 要取的 chunkIndex 集合），不是每个命中查一次：
     * top5 扩 1 片 = 最多 15 次查询 vs 1 次，问答是同步接口，差的是用户可感知的延迟。
     */
    private List<KbChunkHit> expandNeighbors(Long tenantId, List<KbChunkHit> hits, int expand) {
        List<KbChunkHit> result = new ArrayList<>(hits);
        if (expand <= 0) {
            return result;
        }
        // docId -> 需要补的 chunkIndex
        Map<Long, Set<Integer>> wanted = new LinkedHashMap<>();
        Set<String> existing = new LinkedHashSet<>();
        for (KbChunkHit hit : hits) {
            existing.add(key(hit.getDocId(), hit.getChunkIndex()));
        }
        for (KbChunkHit hit : hits) {
            if (hit.getDocId() == null || hit.getChunkIndex() == null) {
                continue;
            }
            Set<Integer> indexes = wanted.computeIfAbsent(hit.getDocId(), d -> new LinkedHashSet<>());
            for (int offset = -expand; offset <= expand; offset++) {
                int index = hit.getChunkIndex() + offset;
                if (index < 0 || existing.contains(key(hit.getDocId(), index))) {
                    continue;
                }
                indexes.add(index);
            }
        }
        if (wanted.isEmpty()) {
            return result;
        }

        for (Map.Entry<Long, Set<Integer>> entry : wanted.entrySet()) {
            try {
                List<KbChunkDO> neighbors = kbChunkMapper.selectList(new LambdaQueryWrapper<KbChunkDO>()
                        .select(KbChunkDO::getId, KbChunkDO::getDocId, KbChunkDO::getChunkIndex,
                                KbChunkDO::getContent, KbChunkDO::getHeadingPath, KbChunkDO::getCharCount)
                        .eq(KbChunkDO::getTenantId, tenantId)
                        .eq(KbChunkDO::getDocId, entry.getKey())
                        .in(KbChunkDO::getChunkIndex, entry.getValue()));
                for (KbChunkDO chunk : neighbors) {
                    KbChunkHit neighbor = new KbChunkHit();
                    neighbor.setId(chunk.getId());
                    neighbor.setDocId(chunk.getDocId());
                    neighbor.setChunkIndex(chunk.getChunkIndex());
                    neighbor.setContent(chunk.getContent());
                    neighbor.setHeadingPath(chunk.getHeadingPath());
                    neighbor.setCharCount(chunk.getCharCount());
                    // 扩出来的块没有自己的相似度，继承 0：它只是上下文补充，不该出现在「引用来源」里
                    neighbor.setScore(0d);
                    result.add(neighbor);
                }
            } catch (Exception e) {
                // 扩片失败只影响上下文完整性，不能让整个问答失败
                log.warn("[expandNeighbors][扩片失败 docId({}) err({})]", entry.getKey(), e.getMessage());
            }
        }
        return result;
    }

    // ==================== context 拼装 ====================

    /**
     * 按文档分组拼 context，每块带来源标注
     *
     * 标注格式 {@code [文档名 · 章节]}：模型被要求「只依据资料回答」，
     * 有出处标注时它更倾向复述而非发挥；用户看到答案里的引用也能自己核对。
     */
    private String buildContext(List<KbChunkHit> chunks, Map<Long, String> docNames) {
        Map<Long, List<KbChunkHit>> grouped = new LinkedHashMap<>();
        for (KbChunkHit chunk : chunks) {
            grouped.computeIfAbsent(chunk.getDocId(), d -> new ArrayList<>()).add(chunk);
        }

        StringBuilder context = new StringBuilder();
        for (Map.Entry<Long, List<KbChunkHit>> entry : grouped.entrySet()) {
            List<KbChunkHit> docChunks = entry.getValue();
            docChunks.sort((a, b) -> Integer.compare(
                    a.getChunkIndex() == null ? 0 : a.getChunkIndex(),
                    b.getChunkIndex() == null ? 0 : b.getChunkIndex()));
            String docName = docNames.getOrDefault(entry.getKey(), "未命名文档");
            Set<Integer> seen = new LinkedHashSet<>();
            for (KbChunkHit chunk : docChunks) {
                if (chunk.getContent() == null || !seen.add(chunk.getChunkIndex())) {
                    continue;
                }
                if (context.length() + chunk.getContent().length() > MAX_CONTEXT_CHARS) {
                    return context.toString().strip();
                }
                context.append('[').append(docName);
                if (StrUtil.isNotBlank(chunk.getHeadingPath())) {
                    // headingPath 里已经含文档名（切块时拼的），只取章节部分，避免「手册 > 手册 > 第3章」
                    String section = stripDocName(chunk.getHeadingPath(), docName);
                    if (StrUtil.isNotBlank(section)) {
                        context.append(" · ").append(section);
                    }
                }
                context.append("]\n").append(chunk.getContent().strip()).append("\n\n");
            }
        }
        return context.toString().strip();
    }

    private static String stripDocName(String headingPath, String docName) {
        String path = headingPath.strip();
        if (StrUtil.isNotBlank(docName) && path.startsWith(docName)) {
            path = path.substring(docName.length()).replaceFirst("^\\s*>\\s*", "");
        }
        return path;
    }

    // ==================== 其它 ====================

    /**
     * 批量取命中块所属的文档
     *
     * 一次 selectBatchIds 而不是逐个查：topK 默认 5，问答是同步接口，
     * 5 次往返和 1 次的差距用户能感觉到。查不到时返回空 map，由调用方按「不存在」处理。
     */
    private Map<Long, KbDocumentDO> loadDocs(List<KbChunkHit> hits) {
        Set<Long> docIds = new LinkedHashSet<>();
        for (KbChunkHit hit : hits) {
            if (hit.getDocId() != null) {
                docIds.add(hit.getDocId());
            }
        }
        Map<Long, KbDocumentDO> docs = new LinkedHashMap<>();
        if (docIds.isEmpty()) {
            return docs;
        }
        try {
            for (KbDocumentDO doc : kbDocumentMapper.selectBatchIds(docIds)) {
                docs.put(doc.getId(), doc);
            }
        } catch (Exception e) {
            log.warn("[loadDocs][读取文档失败 err({})]", e.getMessage());
        }
        return docs;
    }

    /**
     * 文档是否可召回：启用 + 处理完成（status=3）。
     *
     * <p>为什么必须看 status：导入失败/向量化中断时，可能已经写入了一部分分块
     * （批量插入按 500 一片，前几片成功、后一片失败）。这些残留分块在库里看起来
     * 和正常分块没有区别，只按 enabled 过滤会把「导入失败文档」的半截内容召回，
     * 拼进 prompt 后模型会据此编出看似有依据的答案。
     * 失败文档的清理见 KbIndexService / KbImportExportService 的失败分支，
     * 这里是最后一道闸：即使清理没跑成功，也不能被检索到。
     */
    private static boolean isEnabled(KbDocumentDO doc) {
        return doc != null
                && !Integer.valueOf(0).equals(doc.getEnabled())
                && Integer.valueOf(STATUS_READY).equals(doc.getStatus());
    }

    private static Map<Long, String> toDocNames(Map<Long, KbDocumentDO> docs) {
        Map<Long, String> names = new LinkedHashMap<>();
        docs.forEach((id, doc) -> names.put(id, StrUtil.blankToDefault(doc.getName(), "未命名文档")));
        return names;
    }

    private List<RetrievalResult.Hit> toViewModel(List<KbChunkHit> hits, Map<Long, String> docNames,
                                                  Map<String, String> sources) {
        List<RetrievalResult.Hit> result = new ArrayList<>(hits.size());
        for (KbChunkHit hit : hits) {
            result.add(new RetrievalResult.Hit(
                    hit.getDocId(),
                    docNames.getOrDefault(hit.getDocId(), "未命名文档"),
                    hit.getChunkIndex(),
                    hit.getHeadingPath(),
                    hit.getContent(),
                    hit.getScore(),
                    sources.getOrDefault(key(hit.getDocId(), hit.getChunkIndex()), null)));
        }
        return result;
    }

    private static String key(Long docId, Integer index) {
        return docId + "-" + index;
    }

    private int defaultTopK() {
        Integer k = kbProperties.getRetrieve().getTopK();
        return k == null || k <= 0 ? 5 : k;
    }

    private double defaultThreshold() {
        Double t = kbProperties.getRetrieve().getThreshold();
        return t == null ? 0.35d : t;
    }

    private int expandCount() {
        Integer n = kbProperties.getRetrieve().getNeighborExpand();
        if (n == null || n <= 0) {
            return 0;
        }
        return Math.min(n, MAX_EXPAND);
    }

    /**
     * 检索结果
     *
     * @param context 已经拼好、可直接塞进 prompt 的上下文文本；没有命中时为空串
     * @param hits    命中列表（不含扩出来的邻居），对应 BrandKbAskRespVO.Reference
     * @param mode    实际检索模式：{@link #MODE_VECTOR}、{@link #MODE_HYBRID} 或 {@link #MODE_KEYWORD}；
     *                无命中时也记录本次走的是哪条通道，便于前端展示与排查
     */
    public record RetrievalResult(String context, List<Hit> hits, String mode) {

        /** 兼容旧调用点：不传模式，mode 留 null */
        public RetrievalResult(String context, List<Hit> hits) {
            this(context, hits, null);
        }

        public static RetrievalResult empty() {
            return new RetrievalResult("", List.of(), null);
        }

        public static RetrievalResult empty(String mode) {
            return new RetrievalResult("", List.of(), mode);
        }

        public boolean isEmpty() {
            return StrUtil.isBlank(context);
        }

        /**
         * @param docName     文档名 → Reference.title
         * @param headingPath 章节链 → Reference.knowledgeTitle
         * @param content     块正文 → Reference.content
         * @param score       余弦相似度；关键词降级时为 null
         */
        public record Hit(Long docId, String docName, Integer chunkIndex, String headingPath,
                          String content, Double score, String source) {
            public Hit(Long docId, String docName, Integer chunkIndex, String headingPath,
                       String content, Double score) {
                this(docId, docName, chunkIndex, headingPath, content, score, null);
            }
        }
    }
}
