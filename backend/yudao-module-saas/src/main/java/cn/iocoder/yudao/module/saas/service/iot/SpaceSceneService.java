/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneActivateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneRespVO;

import java.util.List;

/**
 * 空间场景绑定服务：列表 / 绑定 / 激活
 */
public interface SpaceSceneService {

    /** 包内场景列表：manifest 场景与已存绑定行合并返回 */
    List<SpaceSceneRespVO> listScenes(Long packageId);

    /** 绑定场景（本地场景 sceneId 或原生实体 nativeEntityId；两者均空表示解绑） */
    SpaceSceneRespVO bindScene(SpaceSceneBindReqVO reqVO);

    /**
     * 激活场景：原生通道调 HA 场景实体；派生通道按 manifest 动作逐条下发。
     * 虚拟实例拒绝执行；dryRun=true 只做解析与校验，不实际调用 HA。
     */
    SpaceSceneActivateRespVO activateScene(Long packageId, String sceneKey, Long instanceId, Boolean dryRun);
}
