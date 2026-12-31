/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseApprovalLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PurchaseApprovalLogMapper extends BaseMapperX<PurchaseApprovalLogDO> {

    /**
     * 一张单据的审批流水，按时间正序（先提交后通过，读起来才是一条时间线）
     *
     * 用 createTime 升序而不是 id 升序：日志由不同事务写入，
     * 雪花 id 的先后与业务动作的先后在跨节点部署时不一定一致，时间列更贴合语义。
     */
    default List<PurchaseApprovalLogDO> selectListByDoc(Integer docType, Long docId) {
        return selectList(new LambdaQueryWrapperX<PurchaseApprovalLogDO>()
                .eq(PurchaseApprovalLogDO::getDocType, docType)
                .eq(PurchaseApprovalLogDO::getDocId, docId)
                .orderByAsc(PurchaseApprovalLogDO::getCreateTime)
                .orderByAsc(PurchaseApprovalLogDO::getId));
    }

}
