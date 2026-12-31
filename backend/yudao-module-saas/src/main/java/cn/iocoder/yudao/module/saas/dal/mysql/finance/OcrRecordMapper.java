/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.OcrRecordDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OcrRecordMapper extends BaseMapperX<OcrRecordDO> {
    default PageResult<OcrRecordDO> selectScopedPage(PageParam page, Integer ocrStatus, Integer confirmStatus, String keyword, Long deptId) {
        LambdaQueryWrapperX<OcrRecordDO> wrapper = new LambdaQueryWrapperX<OcrRecordDO>()
                .eqIfPresent(OcrRecordDO::getOcrStatus, ocrStatus)
                .eqIfPresent(OcrRecordDO::getConfirmStatus, confirmStatus)
                .likeIfPresent(OcrRecordDO::getInvoiceNo, keyword);
        DeptScopeUtils.applyDeptScope(wrapper, OcrRecordDO::getDeptId, deptId);
        wrapper.orderByDesc(OcrRecordDO::getId);
        return selectPage(page, wrapper);
    }
}
