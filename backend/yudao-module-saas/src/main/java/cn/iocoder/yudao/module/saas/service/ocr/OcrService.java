/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.ocr;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrRecordCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrRecordUpdateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.OcrRecordDO;

public interface OcrService {
    PageResult<OcrRecordDO> page(PageParam page, Integer ocrStatus, Integer confirmStatus, String keyword, Long deptId);
    Long createAndRecognize(OcrRecordCreateReqVO reqVO);
    void updateManual(OcrRecordUpdateReqVO reqVO);
    Long confirmBooking(Long id, OcrConfirmReqVO reqVO);
    OcrRecordDO get(Long id);
}
