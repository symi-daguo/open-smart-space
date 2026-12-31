/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplatePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractTemplateDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EleContractTemplateMapper extends BaseMapperX<EleContractTemplateDO> {

    default PageResult<EleContractTemplateDO> selectPage(EleContractTemplatePageReqVO reqVO) {
        LambdaQueryWrapperX<EleContractTemplateDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(EleContractTemplateDO::getName, reqVO.getName())
                .likeIfPresent(EleContractTemplateDO::getTemplateNo, reqVO.getTemplateNo())
                .eqIfPresent(EleContractTemplateDO::getEnabled, reqVO.getEnabled());
        wrapper.orderByDesc(EleContractTemplateDO::getId);
        return selectPage(reqVO, wrapper);
    }

}
