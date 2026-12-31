/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.aftersale;

import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleConfigSaveReqVO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 售后类型 / 解决方式 Service
 *
 * 两者是一对「平行字典」，CRUD 完全同构，所以放在一个 Service 里。
 * 拆成两个接口会得到两个只有类型名不同的实现类，维护成本翻倍而收益为零。
 */
public interface AftersaleConfigService {

    List<AftersaleConfigRespVO> getTypeList();

    Long createType(@Valid AftersaleConfigSaveReqVO reqVO);

    void updateType(@Valid AftersaleConfigSaveReqVO reqVO);

    void deleteType(Long id);

    List<AftersaleConfigRespVO> getSolutionList();

    Long createSolution(@Valid AftersaleConfigSaveReqVO reqVO);

    void updateSolution(@Valid AftersaleConfigSaveReqVO reqVO);

    void deleteSolution(Long id);

}
