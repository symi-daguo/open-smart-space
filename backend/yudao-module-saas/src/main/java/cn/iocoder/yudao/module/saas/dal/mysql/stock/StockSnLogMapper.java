/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSnLogDO;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface StockSnLogMapper extends BaseMapperX<StockSnLogDO> {

    default PageResult<StockSnLogDO> selectPage(StockSnPageReqVO reqVO) {
        LambdaQueryWrapperX<StockSnLogDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(StockSnLogDO::getSnCode,
                        StringUtils.hasText(reqVO.getSnCode()) ? reqVO.getSnCode().trim() : null)
                .eqIfPresent(StockSnLogDO::getProductId, reqVO.getProductId())
                .eqIfPresent(StockSnLogDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockSnLogDO::getStatus, reqVO.getStatus())
                .likeIfPresent(StockSnLogDO::getOutBizNo,
                        StringUtils.hasText(reqVO.getOutBizNo()) ? reqVO.getOutBizNo().trim() : null);
        // 台账看的是「最近扫的码」，按 id 倒序
        wrapper.orderByDesc(StockSnLogDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 按「产品 + SN 码集合」批量查台账
     *
     * 一次 IN 查询取全部待校验的码，而不是每行一次：一张单 20 行 × 每行 5 个码，
     * 逐条查就是 100 次往返。返回值里**可能少于请求数**（码不存在），
     * 由调用方比对差集来报「哪个码不存在」。
     */
    default List<StockSnLogDO> selectListByProductAndCodes(Long productId, Collection<String> snCodes) {
        if (productId == null || snCodes == null || snCodes.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<StockSnLogDO>()
                .eq(StockSnLogDO::getProductId, productId)
                .in(StockSnLogDO::getSnCode, snCodes));
    }

    /** 追溯：一个 SN 码的全部台账行（正常情况下只有一行，见 uk_stock_sn_code） */
    default List<StockSnLogDO> selectListByCode(String snCode) {
        if (!StringUtils.hasText(snCode)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<StockSnLogDO>()
                .eq(StockSnLogDO::getSnCode, snCode.trim())
                .orderByAsc(StockSnLogDO::getId));
    }

    /** 详情页回填 SN：按出库单号一次取全，再在内存里按产品分组 */
    default List<StockSnLogDO> selectListByOutBizNo(String outBizNo) {
        if (!StringUtils.hasText(outBizNo)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<StockSnLogDO>()
                .eq(StockSnLogDO::getOutBizNo, outBizNo)
                .orderByAsc(StockSnLogDO::getId));
    }

}
