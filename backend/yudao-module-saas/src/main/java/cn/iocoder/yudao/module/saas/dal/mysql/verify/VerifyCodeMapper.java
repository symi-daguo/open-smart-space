/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.verify;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyCodeDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface VerifyCodeMapper extends BaseMapperX<VerifyCodeDO> {

    default List<VerifyCodeDO> selectListByBatch(Long batchId) {
        return selectList(new LambdaQueryWrapperX<VerifyCodeDO>()
                .eq(VerifyCodeDO::getBatchId, batchId)
                .orderByAsc(VerifyCodeDO::getCode));
    }

    /** 按码查（扫码核销前的定位；真正拦住并发的是后面的条件更新） */
    default VerifyCodeDO selectByCode(String code) {
        List<VerifyCodeDO> list = selectList(new LambdaQueryWrapperX<VerifyCodeDO>()
                .eq(VerifyCodeDO::getCode, code)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 本批已有哪些码（生成时用来避开重复） */
    default List<VerifyCodeDO> selectCodesByBatch(Long batchId) {
        return selectList(new LambdaQueryWrapperX<VerifyCodeDO>()
                .eq(VerifyCodeDO::getBatchId, batchId));
    }

    /**
     * 按状态聚合统计。
     *
     * <p>核销一次只需要 4 个数字，原来 statistics() 却把整批最多 1 万个码全查出来再
     * stream 计数，扫码高峰期等于每扫一次就拉一遍全表。改成 COUNT/GROUP BY。
     * selectMaps 走 MyBatis-Plus，租户条件与逻辑删除仍会自动拼上。
     */
    default List<Map<String, Object>> countByStatus(Long batchId) {
        return selectMaps(new QueryWrapper<VerifyCodeDO>()
                .select("status", "COUNT(*) AS cnt")
                .eq("batch_id", batchId)
                .groupBy("status"));
    }
}
