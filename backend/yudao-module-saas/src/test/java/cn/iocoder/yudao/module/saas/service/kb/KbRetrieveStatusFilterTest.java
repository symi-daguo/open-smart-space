/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbChunkHit;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbDocumentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbChunkMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbDocumentMapper;
import cn.iocoder.yudao.module.saas.framework.kb.config.KbProperties;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 知识库召回状态闸门回归：导入失败文档的残留分块不能被召回。
 *
 * <p>用「向量化不可用 → 走关键词降级」构造最小路径，只验证召回后的 status 过滤。
 */
public class KbRetrieveStatusFilterTest {

    /**
     * retrieve() 在向量路径下也会先跑 keywordSearch（混合召回），后者用 LambdaQueryWrapper 引用
     * KbChunkDO::getXxx；这里没有 Spring 容器，必须手动初始化 MyBatis-Plus 的实体元数据缓存，
     * 否则单测报「can not find lambda cache for this entity」。
     */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), KbChunkDO.class);
    }

    private KbRetrieveService service(KbDocumentDO doc) throws Exception {
        KbEmbeddingClient embedding = mock(KbEmbeddingClient.class);
        // 走向量检索路径：避免关键词降级里的 LambdaQueryWrapper 依赖 MyBatis 元数据初始化
        when(embedding.embed(anyLong(), anyString(), anyBoolean()))
                .thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        KbChunkHit hit = new KbChunkHit();
        hit.setId(100L);
        hit.setDocId(doc.getId());
        hit.setChunkIndex(0);
        hit.setContent("整机保修两年");
        hit.setCharCount(6);
        hit.setScore(0.9d);

        KbChunkMapper chunkMapper = mock(KbChunkMapper.class);
        when(chunkMapper.knnSearch(anyLong(), any(), any(), anyInt())).thenReturn(List.of(hit));

        KbDocumentMapper docMapper = mock(KbDocumentMapper.class);
        when(docMapper.selectBatchIds(anyCollection())).thenReturn(List.of(doc));

        KbProperties properties = new KbProperties();
        properties.getRetrieve().setNeighborExpand(0);

        KbRetrieveService svc = new KbRetrieveService();
        set(svc, "kbChunkMapper", chunkMapper);
        set(svc, "kbDocumentMapper", docMapper);
        set(svc, "kbEmbeddingClient", embedding);
        set(svc, "kbProperties", properties);
        return svc;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = KbRetrieveService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static KbDocumentDO doc(int status) {
        KbDocumentDO doc = new KbDocumentDO();
        doc.setId(1L);
        doc.setTenantId(1L);
        doc.setName("售后政策.md");
        doc.setEnabled(1);
        doc.setStatus(status);
        return doc;
    }

    @Test
    void 导入失败文档的残留分块不参与召回() throws Exception {
        KbRetrieveService.RetrievalResult result =
                service(doc(4)).retrieve(1L, null, "保修多久");

        assertTrue(result.hits().isEmpty(), "status=4 的失败文档不能出现在引用里");
        assertTrue(result.isEmpty(), "失败文档的分块不能被拼进 context");
    }

    @Test
    void 处理中的文档不参与召回() throws Exception {
        KbRetrieveService.RetrievalResult result =
                service(doc(2)).retrieve(1L, null, "保修多久");

        assertTrue(result.isEmpty(), "status=2（向量化中）的分块可能不完整，不能召回");
    }

    @Test
    void 就绪文档正常召回() throws Exception {
        KbRetrieveService.RetrievalResult result =
                service(doc(3)).retrieve(1L, null, "保修多久");

        assertEquals(1, result.hits().size());
        assertTrue(result.context().contains("整机保修两年"));
    }
}
