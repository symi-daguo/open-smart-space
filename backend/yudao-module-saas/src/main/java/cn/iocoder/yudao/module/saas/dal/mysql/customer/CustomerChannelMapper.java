/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelStatRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerChannelDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 获客渠道 Mapper
 */
@Mapper
public interface CustomerChannelMapper extends BaseMapperX<CustomerChannelDO> {

    /** 全部渠道（管理列表 / 统计页），按 sort 升序；sort 相同按 id 兜底 */
    default List<CustomerChannelDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<CustomerChannelDO>()
                .orderByAsc(CustomerChannelDO::getSort)
                .orderByAsc(CustomerChannelDO::getId));
    }

    /** 启用中的渠道（客户表单下拉用）；停用的渠道不再允许新建客户时选 */
    default List<CustomerChannelDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<CustomerChannelDO>()
                .eq(CustomerChannelDO::getEnabled, 1)
                .orderByAsc(CustomerChannelDO::getSort)
                .orderByAsc(CustomerChannelDO::getId));
    }

    default CustomerChannelDO selectByName(String name) {
        List<CustomerChannelDO> list = selectList(new LambdaQueryWrapperX<CustomerChannelDO>()
                .eq(CustomerChannelDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default CustomerChannelDO selectByCode(String code) {
        List<CustomerChannelDO> list = selectList(new LambdaQueryWrapperX<CustomerChannelDO>()
                .eq(CustomerChannelDO::getCode, code)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default Long selectCountByName(String name, Long excludeId) {
        LambdaQueryWrapperX<CustomerChannelDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerChannelDO::getName, name);
        wrapper.ne(excludeId != null, CustomerChannelDO::getId, excludeId);
        return selectCount(wrapper);
    }

    default Long selectCountByCode(String code, Long excludeId) {
        LambdaQueryWrapperX<CustomerChannelDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerChannelDO::getCode, code);
        wrapper.ne(excludeId != null, CustomerChannelDO::getId, excludeId);
        return selectCount(wrapper);
    }

    /** 当前最大排序值，新增时接到末尾 */
    default Integer selectMaxSort() {
        List<CustomerChannelDO> list = selectList(new LambdaQueryWrapperX<CustomerChannelDO>()
                .orderByDesc(CustomerChannelDO::getSort)
                .last("LIMIT 1"));
        return list.isEmpty() || list.get(0).getSort() == null ? 0 : list.get(0).getSort();
    }

    /**
     * 渠道转化统计（「渠道客户」页上方卡片的数据源）
     *
     * <h3>为什么要写成原生聚合而不是在 Java 里循环算</h3>
     * 渠道数量 × 客户数量是笛卡尔积级的开销：10 个渠道如果每个都打一次
     * count，就是 10 次全表扫描；一条 GROUP BY 只扫一遍。
     *
     * <h3>口径</h3>
     *   customer_count  该渠道下未删除的客户数
     *   deal_count      其中 status = 3（签约客户）
     *   deal_amount     签约客户名下方案最终金额之和（plan_main.final_amount）
     * 方案金额先按 customer_id 聚合成派生表再 JOIN：
     * 直接在明细上 JOIN 会把一个客户的多个方案算成多行，customer_count 被放大，
     * 「10 个客户 30 个方案」会显示成 30 个客户 —— 这种错数比没有统计更糟。
     *
     * <h3>为什么从 crm_channel 出发 LEFT JOIN</h3>
     * 零客户的渠道必须出现在卡片上（值是 0），否则老板以为「这个渠道没建」，
     * 实际是「这个渠道一个客户都没拉到」—— 这两件事的决策含义完全相反。
     *
     * tenant_id 由 TenantLineInnerInterceptor 自动追加到 SQL 里涉及的每张表；
     * deleted 是原生 SQL，@TableLogic 不生效，必须手写（三处：channel / customer / plan_main）。
     */
    @Select("SELECT ch.id AS channel_id, ch.name AS channel_name, ch.code AS channel_code, "
            + "ch.enabled AS enabled, "
            + "COALESCE(s.customer_count, 0) AS customer_count, "
            + "COALESCE(s.deal_count, 0) AS deal_count, "
            + "COALESCE(s.deal_amount, 0) AS deal_amount "
            + "FROM crm_channel ch "
            + "LEFT JOIN ("
            + "  SELECT c.channel_id, "
            + "         COUNT(*) AS customer_count, "
            + "         COUNT(*) FILTER (WHERE c.status = 3) AS deal_count, "
            + "         COALESCE(SUM(CASE WHEN c.status = 3 THEN COALESCE(a.deal_amount, 0) ELSE 0 END), 0) AS deal_amount "
            + "  FROM crm_customer c "
            + "  LEFT JOIN ("
            + "    SELECT customer_id, SUM(final_amount) AS deal_amount "
            + "    FROM plan_main WHERE deleted = 0 GROUP BY customer_id"
            + "  ) a ON a.customer_id = c.id "
            + "  WHERE c.deleted = 0 AND c.channel_id IS NOT NULL "
            + "  GROUP BY c.channel_id"
            + ") s ON s.channel_id = ch.id "
            + "WHERE ch.deleted = 0 "
            + "ORDER BY ch.sort ASC, ch.id ASC")
    List<CustomerChannelStatRespVO> selectChannelStat();
}
