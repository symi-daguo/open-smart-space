/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingProposeResultVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingSaveReqVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 空间对象绑定服务：提案 / 保存 / 解绑
 */
public interface SpaceBindingService {

    /**
     * 按包内对象生成候选设备提案（按匹配置信度排序，附差距说明）。
     *
     * @param packageId     空间包编号
     * @param instanceId    HA 实例编号；不传则全实例候选
     * @param minConfidence 最低置信度过滤；空按 0.5
     * @param objectIds     指定对象标识列表；空表示包内全部对象
     */
    SpaceBindingProposeResultVO propose(Long packageId, Long instanceId, BigDecimal minConfidence, List<String> objectIds);

    /** 保存手动绑定（upsert；域不匹配 / 版本冲突抛业务异常）；deviceId 与 entityId 均空时解绑 */
    SpaceBindingRespVO saveBinding(SpaceBindingSaveReqVO reqVO);

    /** 解绑：删除绑定行；记录不存在时幂等返回 */
    void unbind(Long packageId, String objectId, Integer expectedRevision);

    /** 包内全部绑定记录 */
    List<SpaceBindingRespVO> listBindings(Long packageId);
}
