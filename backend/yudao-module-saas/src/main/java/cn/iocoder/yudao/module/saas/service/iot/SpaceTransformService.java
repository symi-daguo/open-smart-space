/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformSaveReqVO;

import java.util.List;

/**
 * 空间对象变换覆盖服务
 *
 * transform 表只存人工覆盖行；未覆盖项从 manifest 动态计算（anchor=0、rot=0、scale=1、
 * source=manifest、revision=0），不预填。
 */
public interface SpaceTransformService {

    /** 保存 / 更新对象位姿缩放覆盖（upsert；版本冲突抛业务异常） */
    SpaceTransformRespVO upsert(SpaceTransformSaveReqVO reqVO);

    /** 包内对象的变换视图：覆盖行 + manifest 兜底值合并返回 */
    List<SpaceTransformRespVO> list(Long packageId);
}
