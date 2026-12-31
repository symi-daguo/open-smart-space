/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.kb;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkHit;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 知识库分块 Mapper（向量写入 + 向量检索）
 *
 * 解决什么问题：知识库的核心两条 SQL 都在这里 ——
 *   ① 批量把「正文 + 1024 维向量」写进 kb_chunk；
 *   ② 拿一个问题向量做 topK 余弦检索，返回最像的几块正文。
 *
 * 为什么不用 MyBatis-Plus 的 insert 而是手写 @Insert + foreach：
 *   embedding 列是 pgvector 的 vector 类型，必须在 SQL 里 CAST，
 *   而且要显式指定 PgVectorTypeHandler。MP 生成的 insert 拿不到这个 CAST 位置，
 *   只能按 DO 字段注解走 —— 单条插入几百次网络往返，重建一份 300 页 PDF 要几十秒。
 *   批量插入把往返压到「块数 / 500」次。
 *
 * 为什么检索用 @Select 注解而不是 XML：
 *   `<=>` 里的 `<` 在 XML 里必须转义成 `&lt;`，写在 XML 里一旦漏转义，
 *   报错发生在 Spring 启动解析 mapper 时（"元素内容必须由格式正确的字符数据组成"），
 *   和业务 SQL 完全联系不起来，排查过一次就够。注解里是 Java 字符串，
 *   没有 XML 解析这一步，`<=>` 原样写。
 *
 * 为什么 here 的 SELECT 全部用「c.」前缀 + 不带 <script>：
 *   租户插件会对每条 SQL 做一次 jsqlparser 解析并追加 tenant_id 条件，
 *   SQL 越简单越不容易撞上解析器的方言边界（例如 `? IS NULL` 这种
 *   PG 自己都推断不出类型的写法，见 knnSearch 里的强制 cast）。
 */
@Mapper
public interface KbChunkMapper extends BaseMapperX<KbChunkDO> {

    /**
     * 批量插入分块（含向量）
     *
     * embedding 为 null 的分块也能插（status=2 向量化中 时先落正文，再补向量），
     * 所以 handler 上必须显式给 jdbcType=OTHER —— 否则 MyBatis 在参数为 null 时
     * 会抛 "JDBC requires that the JdbcType must be specified for all nullable parameters"。
     *
     * 调用约束：
     *   1) 每条 KbChunkDO 的 id / tenantId / docId / chunkIndex / content 必须由调用方填好，
     *      id 不会自动生成（雪花由 MP 的 ASSIGN_ID 只在 insert(DO) 时生效，
     *      走 @Insert 时不经过 MP 的主键填充逻辑）。未填 id 会直接主键空值报错。
     *      填法沿用项目里已有的做法：IdWorker.getId()（见 StockServiceImpl 里建余额行）。
     *   2) 一次最多 500 条：500 × 10 个占位符 = 5000 参数，远低于 PG 的 65535 上限，
     *      也避免单条 SQL 过大被慢查询日志盯上。
     *   3) 不写 ON CONFLICT DO NOTHING：重建索引的正确顺序是「先 deleteByDocId 再插」，
     *      真撞上 uk_kb_chunk_doc_idx 说明并发重建了同一份文档，
     *      应该整批失败让人看见，而不是静默丢一半块。
     */
    @Insert("<script>"
            + "INSERT INTO kb_chunk "
            + "(id, tenant_id, brand_id, doc_id, chunk_index, content, heading_path, char_count, embedding, create_time) "
            + "VALUES "
            + "<foreach collection='list' item='item' separator=','>"
            + "(#{item.id}, #{item.tenantId}, #{item.brandId}, #{item.docId}, #{item.chunkIndex}, "
            + " #{item.content}, #{item.headingPath}, #{item.charCount}, "
            + " CAST(#{item.embedding, typeHandler=cn.iocoder.yudao.module.saas.dal.typehandler.PgVectorTypeHandler,"
            + " jdbcType=OTHER} AS vector), "
            + " NOW())"
            + "</foreach>"
            + "</script>")
    int insertBatch(@Param("list") List<KbChunkDO> chunks);

    /**
     * 向量检索：取与 queryVec 余弦相似度最高的 topK 个分块
     *
     * 相似度 = 1 - 余弦距离（pgvector 的 <=> 返回距离，越小越像），
     * 所以 score 越大越相关，阈值判断按相似度走（saas.kb.retrieve.threshold）。
     *
     * 关键写法说明：
     *   1) ORDER BY 里必须原样出现 `embedding <=> CAST(? AS vector)`，
     *      不能包一层函数或写 `(SELECT ...)` —— HNSW 索引只认这种形态，
     *      一旦变形查询就退化成全表扫描，而且**不报错**，只是慢几十倍。
     *   2) `#{brandId}::bigint IS NULL OR ...`：直接写 `#{brandId} IS NULL` 时
     *      PG 会报 "could not determine data type of parameter"，因为它推断不出
     *      一个裸占位符的类型；显式 cast 成 bigint 才通过。
     *   3) 不在这里过滤相似度阈值：先按索引取 topK 再在 Service 里按 threshold 剔除，
     *      比把阈值塞进 WHERE 更省事（阈值放 WHERE 时索引仍能用，但 topK 会变成
     *      「不足 K 条」，调用方还得判断条数是否异常）。
     *   4) `embedding IS NOT NULL`：向量化失败的块正文还在，但不该参与打分
     *      （NULL 参与距离计算会整行被排除，加了条件只是让意图显式）。
     *   5) 品牌条件是「本品牌 或 公共库」：`#{brandId} IS NULL OR c.brand_id IS NULL
     *      OR c.brand_id = #{brandId}`。原来只写了 `= #{brandId}`，等于把 brand_id IS NULL
     *      的公共文档整个挡在外面 —— 而 kb_document.brand_id 的语义正是「为空 = 全租户公共，
     *      任何品牌都能检索到」。少这一条 → 挂在品牌 A 的知识库永远问不出公共手册，
     *      表现是「明明传了文档却答不知道」，且没有任何报错。
     *
     * @param tenantId 必传，租户隔离（租户插件也会追加一次同名条件）
     * @param brandId  可空，空表示不限品牌；非空时召回「该品牌 + 公共库」
     * @param queryVec 问题向量，长度必须与列定义一致（1024），否则 PG 报维度不符
     * @param topK     取前几条，调用方按 saas.kb.retrieve.top-k 传入
     */
    @Select("SELECT c.id, c.doc_id, c.chunk_index, c.content, c.heading_path, c.char_count, "
            + "       1 - (c.embedding <=> CAST(#{queryVec, typeHandler=cn.iocoder.yudao.module.saas.dal.typehandler.PgVectorTypeHandler,"
            + " jdbcType=OTHER} AS vector)) AS score "
            + "  FROM kb_chunk c "
            + " WHERE c.tenant_id = #{tenantId} "
            + "   AND (#{brandId}::bigint IS NULL OR c.brand_id IS NULL OR c.brand_id = #{brandId}::bigint) "
            + "   AND c.embedding IS NOT NULL "
            + " ORDER BY c.embedding <=> CAST(#{queryVec, typeHandler=cn.iocoder.yudao.module.saas.dal.typehandler.PgVectorTypeHandler,"
            + " jdbcType=OTHER} AS vector) "
            + " LIMIT #{topK}")
    List<KbChunkHit> knnSearch(@Param("tenantId") Long tenantId,
                               @Param("brandId") Long brandId,
                               @Param("queryVec") float[] queryVec,
                               @Param("topK") int topK);

    /**
     * 删除某份文档的全部分块（物理删除）
     *
     * 重建索引的第一步。为什么是物理删除：块是可再生的派生数据，
     * 逻辑删除会让 HNSW 索引里堆积死向量，反复重建后召回率被稀释。
     * 租户插件会补 tenant_id 条件，跨租户删不掉（这是期望行为）。
     */
    @Delete("DELETE FROM kb_chunk WHERE doc_id = #{docId}")
    int deleteByDocId(@Param("docId") Long docId);

    /**
     * 统计某份文档已有多少分块
     *
     * 用于重建前判断「是否需要真重建」（0 块说明上次根本没成功）以及
     * 回写 kb_document.chunk_count 后做一致性核对。
     */
    @Select("SELECT count(*) FROM kb_chunk WHERE doc_id = #{docId}")
    long countByDocId(@Param("docId") Long docId);

    /**
     * 批量查询「存在 embedding 为空分块」的文档 id 集合
     *
     * 用于文档列表的「需要重建」标记：embedding 就绪后，此前按关键词模式建的
     * 就绪文档（分块向量为 NULL）需要补一次重建。调用方需先按状态筛出候选 docId；
     * docIds 为空时不要调用（foreach 会拼出非法 IN ()）。租户条件由租户拦截器追加。
     */
    @Select("<script>"
            + "SELECT DISTINCT doc_id FROM kb_chunk "
            + "WHERE embedding IS NULL AND doc_id IN "
            + "<foreach collection='docIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    Set<Long> selectDocIdsWithNullEmbedding(@Param("docIds") Collection<Long> docIds);
}
