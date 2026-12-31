/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.kb;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbDocumentDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * 知识库文档 Mapper
 *
 * 解决什么问题：文档列表要按「品牌 + 状态 + 文件名」筛选，
 * 上传后的状态流转（待解析 → 解析中 → 向量化中 → 就绪/失败）要能被批量更新，
 * 重建索引要把 chunk_count 回写到文档行上。
 *
 * 为什么每个查询都显式带 tenantId：
 *   本 DO 继承 BaseDO（不是 TenantBaseDO），但租户插件是按「表」拦截的 ——
 *   TableInfo 存在且没有 @TenantIgnore 就会被拼上 tenant_id 条件。显式再写一遍
 *   有两个作用：① 租户上下文缺失（异步线程）时这里 fail-closed 而不是全表扫；
 *   ② SQL 自解释，读代码的人不用去猜插件补了什么。
 *   注意：租户插件仍会追加一个 tenant_id 条件，两处一致才查得到数据，
 *   跨租户操作（平台后台）必须用 TenantUtils.execute 切上下文，不要绕过这里。
 */
@Mapper
public interface KbDocumentMapper extends BaseMapperX<KbDocumentDO> {

    /**
     * 文档列表分页
     *
     * @param tenantId 必传，当前租户
     * @param brandId  可空，空表示不限品牌（含全租户公共文档）
     * @param status   可空，处理状态筛选
     * @param name     可空，文件名模糊匹配
     */
    default PageResult<KbDocumentDO> selectPage(PageParam pageParam, Long tenantId, Long brandId,
                                                Integer status, String name) {
        return selectPage(pageParam, new LambdaQueryWrapperX<KbDocumentDO>()
                .eq(KbDocumentDO::getTenantId, tenantId)
                .eqIfPresent(KbDocumentDO::getBrandId, brandId)
                .eqIfPresent(KbDocumentDO::getStatus, status)
                .likeIfPresent(KbDocumentDO::getName, name)
                .orderByDesc(KbDocumentDO::getId));
    }

    /**
     * 按状态捞文档，供解析/向量化任务取待办
     *
     * 用 id 升序（= 上传先后），先传的先处理，避免某份大文件一直排在队尾。
     */
    default List<KbDocumentDO> selectListByStatus(Long tenantId, Integer status) {
        return selectList(new LambdaQueryWrapperX<KbDocumentDO>()
                .eq(KbDocumentDO::getTenantId, tenantId)
                .eq(KbDocumentDO::getStatus, status)
                .orderByAsc(KbDocumentDO::getId));
    }

    /**
     * 批量改状态并写失败原因
     *
     * 用一条 SQL 改一批而不是 for 循环 updateById：解析失败往往是「一整批都是扫描件」，
     * 一条一条改会让列表页长时间显示中间态。
     *
     * @param errorMsg 成功时传 null（把上一次的失败原因清掉，否则列表上会出现
     *                 「已就绪」但还挂着旧报错的诡异状态）
     */
    @Update("<script>"
            + "UPDATE kb_document SET status = #{status}, error_msg = #{errorMsg}, update_time = NOW() "
            + "WHERE deleted = 0 AND id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    int updateStatusBatch(@Param("ids") Collection<Long> ids,
                          @Param("status") Integer status,
                          @Param("errorMsg") String errorMsg);

    /**
     * 回写分块数
     *
     * 重建索引跑完后写，用来回答「这份文档到底有没有真的入库」——
     * 状态是 3（就绪）但 chunk_count 还是 0，说明建块成功但向量化静默失败了。
     */
    @Update("UPDATE kb_document SET chunk_count = #{chunkCount}, update_time = NOW() "
            + "WHERE id = #{id} AND deleted = 0")
    int updateChunkCount(@Param("id") Long id, @Param("chunkCount") Integer chunkCount);
}
