/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceBindInstanceReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceProjectOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceTreeRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceDO;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * 部署空间树 Service
 *
 * 一个项目一棵树（城市 → 楼栋 → 楼层 → 房间），HA 实例挂到项目或树上某个节点。
 * 树的 path / level 是派生字段，只由本 Service 维护，见实现类里的注释。
 */
public interface SpaceService {

    Long createSpace(@Valid SpaceSaveReqVO reqVO);

    void updateSpace(@Valid SpaceSaveReqVO reqVO);

    void deleteSpace(Long id);

    SpaceRespVO getSpace(Long id);

    /** 扁平列表（带 path / level / parentId），表格与级联选择器用 */
    List<SpaceRespVO> getSpaceList(Long projectId);

    /** 树形结构，左侧树用；节点上的实例数 / 设备数是**本节点直属**的 */
    List<SpaceTreeRespVO> getSpaceTree(Long projectId);

    /** 每个空间挂了几台实例、几台设备（含子孙，用于「点一层看整层」） */
    List<SpaceRespVO> getInstanceSummary(Long projectId);

    /**
     * 某个空间（含子孙）下挂了哪些实例；spaceId 为空时按 projectId 返回项目全部实例
     *
     * 返回原生行（id / name / spaceId / baseUrl / status / version / location / lastError / spaceName），
     * 不转 HaInstanceRespVO —— 那个 VO 属于实例模块，这里需要多带一个 spaceId，不值得为它加字段。
     */
    List<Map<String, Object>> getSpaceInstances(Long spaceId, Long projectId);

    /** 把实例挂到项目或空间（spaceId 为空 = 项目级） */
    void bindInstance(@Valid SpaceBindInstanceReqVO reqVO);

    SpaceProjectOverviewRespVO getProjectOverview(Long projectId);

    /** 校验存在并返回 DO（内部用） */
    SpaceDO validateSpaceExists(Long id);

}
