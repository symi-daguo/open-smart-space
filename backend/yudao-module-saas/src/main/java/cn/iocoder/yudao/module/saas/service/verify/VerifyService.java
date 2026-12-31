/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.verify;

import cn.iocoder.yudao.module.saas.controller.admin.verify.vo.VerifyVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyCodeDO;

import java.util.List;
import java.util.Map;

/**
 * 核销码 Service
 *
 * <p>业务规则借鉴「表单核销码」，代码用本项目技术栈重写：
 * 8 位大写字母+数字（去掉 0/O/I/1 易混淆）、批量生成 1~10000、
 * 原子核销（status=0 的条件更新）、作废/重置/删除/统计。
 *
 * <p>比原版多做一点：不绑死某个表单，用「批次 + 业务类型」表达，
 * 培训签到、活动入场、优惠券核销都能复用。
 */
public interface VerifyService {

    /** 生成批次与核销码，返回批次编号 */
    Long generate(VerifyVO.GenerateReq reqVO);

    List<VerifyBatchDO> getBatchList();

    List<VerifyCodeDO> getCodeList(Long batchId);

    /** 统计：总数 / 已核销 / 未使用 / 已作废 */
    Map<String, Object> statistics(Long batchId);

    /** 原子核销：同一个码并发只成功一次 */
    VerifyVO.ConsumeResp consume(VerifyVO.ConsumeReq reqVO);

    /** 作废一个未使用的码 */
    void invalidate(Long id);

    /** 重置为未使用（用于现场核错了、需要重新发放） */
    void reset(Long id);

    void deleteCode(Long id);

    void deleteBatch(Long batchId);
}
