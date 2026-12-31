/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.aftersale;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleSolutionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleTypeDO;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleSolutionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleTypeMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AftersaleErrorCode.*;

/**
 * 售后类型 / 解决方式 Service 实现
 *
 * 删除前必须检查引用：类型被工单用过就只允许停用。
 * 直接删会让老工单的 type_id 指向空气，报表按类型统计时那一行会凭空消失。
 */
@Service
@Validated
public class AftersaleConfigServiceImpl implements AftersaleConfigService {

    @Resource
    private AftersaleTypeMapper typeMapper;
    @Resource
    private AftersaleSolutionMapper solutionMapper;
    @Resource
    private AftersaleMapper ticketMapper;

    // ==================== 类型 ====================

    @Override
    public List<AftersaleConfigRespVO> getTypeList() {
        return BeanUtils.toBean(typeMapper.selectListOrdered(), AftersaleConfigRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createType(AftersaleConfigSaveReqVO reqVO) {
        validateTypeNameUnique(reqVO.getName(), null);
        AftersaleTypeDO type = BeanUtils.toBean(reqVO, AftersaleTypeDO.class);
        type.setId(null);
        type.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        type.setStatus(reqVO.getStatus() == null ? 0 : reqVO.getStatus());
        typeMapper.insert(type);
        return type.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateType(AftersaleConfigSaveReqVO reqVO) {
        validateTypeExists(reqVO.getId());
        validateTypeNameUnique(reqVO.getName(), reqVO.getId());
        AftersaleTypeDO updateObj = BeanUtils.toBean(reqVO, AftersaleTypeDO.class);
        typeMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteType(Long id) {
        AftersaleTypeDO type = validateTypeExists(id);
        Long used = ticketMapper.selectCountByTypeId(id);
        if (used != null && used > 0) {
            throw exception(TYPE_IN_USE, type.getName());
        }
        typeMapper.deleteById(id);
    }

    // ==================== 解决方式 ====================

    @Override
    public List<AftersaleConfigRespVO> getSolutionList() {
        return BeanUtils.toBean(solutionMapper.selectListOrdered(), AftersaleConfigRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSolution(AftersaleConfigSaveReqVO reqVO) {
        validateSolutionNameUnique(reqVO.getName(), null);
        AftersaleSolutionDO solution = BeanUtils.toBean(reqVO, AftersaleSolutionDO.class);
        solution.setId(null);
        solution.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        solution.setStatus(reqVO.getStatus() == null ? 0 : reqVO.getStatus());
        solutionMapper.insert(solution);
        return solution.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSolution(AftersaleConfigSaveReqVO reqVO) {
        validateSolutionExists(reqVO.getId());
        validateSolutionNameUnique(reqVO.getName(), reqVO.getId());
        AftersaleSolutionDO updateObj = BeanUtils.toBean(reqVO, AftersaleSolutionDO.class);
        solutionMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSolution(Long id) {
        AftersaleSolutionDO solution = validateSolutionExists(id);
        Long used = ticketMapper.selectCountBySolutionId(id);
        if (used != null && used > 0) {
            throw exception(SOLUTION_IN_USE, solution.getName());
        }
        solutionMapper.deleteById(id);
    }

    // ==================== 私有方法 ====================

    private AftersaleTypeDO validateTypeExists(Long id) {
        AftersaleTypeDO type = id == null ? null : typeMapper.selectById(id);
        if (type == null) {
            throw exception(TICKET_TYPE_NOT_EXISTS);
        }
        return type;
    }

    private void validateTypeNameUnique(String name, Long excludeId) {
        AftersaleTypeDO exists = typeMapper.selectByName(name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(TYPE_NAME_DUPLICATE, name);
        }
    }

    private AftersaleSolutionDO validateSolutionExists(Long id) {
        AftersaleSolutionDO solution = id == null ? null : solutionMapper.selectById(id);
        if (solution == null) {
            throw exception(TICKET_SOLUTION_NOT_EXISTS);
        }
        return solution;
    }

    private void validateSolutionNameUnique(String name, Long excludeId) {
        AftersaleSolutionDO exists = solutionMapper.selectByName(name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(SOLUTION_NAME_DUPLICATE, name);
        }
    }

}
