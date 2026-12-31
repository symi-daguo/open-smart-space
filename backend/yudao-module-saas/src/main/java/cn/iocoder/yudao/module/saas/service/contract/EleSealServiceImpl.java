/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleSealSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleSealDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleSealMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.SEAL_DEFAULT_CONFLICT;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.SEAL_DISABLED;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.SEAL_IMAGE_REQUIRED;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.SEAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.SEAL_OPACITY_INVALID;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.SEAL_TYPE_INVALID;

@Service
@Validated
@Slf4j
public class EleSealServiceImpl implements EleSealService {

    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_CONTRACT = 2;
    private static final int TYPE_PERSONAL = 3;
    private static final int DEFAULT_OPACITY = 100;
    private static final int MIN_OPACITY = 10;
    private static final int MAX_OPACITY = 100;

    @Resource
    private EleSealMapper sealMapper;

    @Override
    public List<EleSealDO> getSealList() {
        return sealMapper.selectListOrderByDefault();
    }

    @Override
    public EleSealDO getSeal(Long id) {
        return validateSealExists(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSeal(EleSealSaveReqVO reqVO) {
        validateSealFields(reqVO);
        // 第一枚印章自动成为默认章：新租户建完印章就该能直接签合同，
        // 否则「签署时必须传 sealId」而前端默认不带，第一次签署一定失败。
        boolean firstSeal = sealMapper.selectCount() == 0;
        boolean wantDefault = Boolean.TRUE.equals(reqVO.getIsDefault()) || firstSeal;

        EleSealDO seal = new EleSealDO();
        copyFields(reqVO, seal);
        seal.setEnabled(1);
        if (wantDefault) {
            // 必须先清掉旧默认章再插：uk_ele_seal_default 是 (tenant_id) WHERE default_flag = 1，
            // 直接插一个 default_flag = 1 会和现存默认章撞唯一约束
            clearDefaultExcept(null);
            seal.setDefaultFlag(1);
        } else {
            seal.setDefaultFlag(0);
        }
        sealMapper.insert(seal);
        return seal.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeal(EleSealSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw exception(SEAL_NOT_EXISTS);
        }
        validateSealExists(reqVO.getId());
        validateSealFields(reqVO);

        EleSealDO updateObj = new EleSealDO();
        updateObj.setId(reqVO.getId());
        copyFields(reqVO, updateObj);
        // defaultFlag 不在这里改：默认章要互斥，走 setDefaultSeal 一条路径，
        // 从「普通印章」直接 update 成默认会让两枚章同时是默认（旧的那个没人清）
        updateObj.setDefaultFlag(null);
        sealMapper.updateById(updateObj);

        if (Boolean.TRUE.equals(reqVO.getIsDefault())) {
            applyDefault(reqVO.getId());
        }
    }

    @Override
    public void deleteSeal(Long id) {
        validateSealExists(id);
        // 逻辑删除：已签署的合同里嵌的是印章图片字节，删掉这条记录不影响历史文件，
        // 但列表里不该再出现（印章作废通常就是因为有人离职或私刻了另一枚）
        sealMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefaultSeal(Long id) {
        validateSealExists(id);
        applyDefault(id);
    }

    @Override
    public EleSealDO validateSealForSign(Long sealId) {
        EleSealDO seal = sealId != null ? sealMapper.selectById(sealId) : sealMapper.selectDefault();
        if (seal == null) {
            throw exception(SEAL_NOT_EXISTS);
        }
        if (!Integer.valueOf(1).equals(seal.getEnabled())) {
            throw exception(SEAL_DISABLED, seal.getName());
        }
        if (!StringUtils.hasText(seal.getImageUrl())) {
            throw exception(SEAL_IMAGE_REQUIRED);
        }
        return seal;
    }

    // ==================== 私有 ====================

    /**
     * 设为默认：先清同租户其它默认章，再设自己
     *
     * 两条 UPDATE 必须在同一事务里，且顺序不能反 —— 只有先清才能绕过
     * uk_ele_seal_default 的唯一约束。并发时唯一索引会挡掉后到的那个，
     * 这里转成可读的业务错误，而不是把 DuplicateKeyException 直接抛给用户。
     */
    private void applyDefault(Long id) {
        clearDefaultExcept(id);
        EleSealDO setDefault = new EleSealDO();
        setDefault.setId(id);
        setDefault.setDefaultFlag(1);
        try {
            sealMapper.updateById(setDefault);
        } catch (DuplicateKeyException e) {
            // PG 在唯一约束冲突后会把整个事务置为 aborted，所以这里只能立刻抛业务异常
            // （由 @Transactional 回滚），不能「吞掉继续执行」
            log.warn("[applyDefault][设置默认印章 {} 冲突]", id, e);
            throw exception(SEAL_DEFAULT_CONFLICT);
        }
    }

    /** 清掉除 keepId 之外的默认章；keepId 为空表示全清 */
    private void clearDefaultExcept(Long keepId) {
        EleSealDO clear = new EleSealDO();
        clear.setDefaultFlag(0);
        LambdaQueryWrapperX<EleSealDO> wrapper = new LambdaQueryWrapperX<EleSealDO>()
                .eq(EleSealDO::getDefaultFlag, 1);
        if (keepId != null) {
            wrapper.ne(EleSealDO::getId, keepId);
        }
        sealMapper.update(clear, wrapper);
    }

    private EleSealDO validateSealExists(Long id) {
        EleSealDO seal = id == null ? null : sealMapper.selectById(id);
        if (seal == null) {
            throw exception(SEAL_NOT_EXISTS);
        }
        return seal;
    }

    private void validateSealFields(EleSealSaveReqVO reqVO) {
        if (!StringUtils.hasText(reqVO.getImageUrl())) {
            throw exception(SEAL_IMAGE_REQUIRED);
        }
        Integer type = reqVO.getType();
        if (type == null || (type != TYPE_COMPANY && type != TYPE_CONTRACT && type != TYPE_PERSONAL)) {
            throw exception(SEAL_TYPE_INVALID);
        }
        Integer opacity = reqVO.getOpacity() == null ? DEFAULT_OPACITY : reqVO.getOpacity();
        if (opacity < MIN_OPACITY || opacity > MAX_OPACITY) {
            throw exception(SEAL_OPACITY_INVALID);
        }
    }

    private void copyFields(EleSealSaveReqVO reqVO, EleSealDO seal) {
        seal.setName(reqVO.getName().trim());
        seal.setSealType(reqVO.getType());
        seal.setImageUrl(reqVO.getImageUrl());
        seal.setImageWidth(reqVO.getWidth());
        seal.setImageHeight(reqVO.getHeight());
        seal.setOpacity(reqVO.getOpacity() == null ? DEFAULT_OPACITY : reqVO.getOpacity());
    }

}
