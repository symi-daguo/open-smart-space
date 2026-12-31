/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanTemplateItemDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PlanTemplateItemMapper extends BaseMapperX<PlanTemplateItemDO> {

    default List<PlanTemplateItemDO> selectListByTemplateId(Long templateId) {
        return selectList(new LambdaQueryWrapperX<PlanTemplateItemDO>()
                .eq(PlanTemplateItemDO::getTemplateId, templateId)
                .orderByAsc(PlanTemplateItemDO::getSort)
                .orderByAsc(PlanTemplateItemDO::getId));
    }

    default void deleteByTemplateId(Long templateId) {
        delete(new LambdaQueryWrapperX<PlanTemplateItemDO>()
                .eq(PlanTemplateItemDO::getTemplateId, templateId));
    }

    /**
     * 批量取模板的「房间数 / 产品数」
     *
     * 一次 GROUP BY 拿完整页模板的计数，不做 N+1。
     * tenant_id 由租户拦截器自动补，deleted 是逻辑删除列、必须手写（原生 @Select 不经过 MP 的删除注入）。
     * 调用方必须保证 templateIds 非空 —— 空的 IN () 是语法错误。
     */
    @Select({"<script>",
            "SELECT template_id AS id,",
            "       COUNT(DISTINCT room_name) AS room_count,",
            "       COUNT(DISTINCT product_id) AS product_count",
            "  FROM plan_template_item",
            " WHERE deleted = 0 AND template_id IN",
            "   <foreach collection='templateIds' item='tid' open='(' separator=',' close=')'>#{tid}</foreach>",
            " GROUP BY template_id",
            "</script>"})
    List<PlanTemplateRespVO> selectCounts(@Param("templateIds") Collection<Long> templateIds);
}
