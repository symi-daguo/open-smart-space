/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneTemplateDO;

import java.util.List;
import java.util.Map;

/**
 * 场景模板（配方）服务
 *
 * 职责边界：只管「模板 → 项目场景」的翻译，不负责下发。
 * 场景下发仍然走 {@link SceneService#dispatch}，那是唯一真会碰设备的口子。
 */
public interface SceneTemplateService {

    /**
     * 当前租户可见的模板（平台级 + 自建）
     *
     * 平台级模板 tenant_id=0，租户拦截器会把它们过滤掉，所以内部必须走 executeIgnore。
     */
    List<SceneTemplateDO> listVisibleTemplates();

    /**
     * 把模板应用到某个项目，生成一条真实的 iot_scene
     *
     * @param templateId 模板编号
     * @param projectId  项目编号
     * @return 生成的场景编号
     */
    Long applyToProject(Long templateId, Long projectId);

    /**
     * 预演：这个模板应用到该项目后，每条动作能匹配到几台设备
     *
     * 存在的意义是「先看再点」。客户点了应用才发现一半动作找不到设备，
     * 那种体验比一开始就告诉他「你家没装窗帘电机」糟得多。
     *
     * @return {
     *   matched: [{delayMs, domain, service, room, devices:[{entityId, name}]}],
     *   missing: [{domain, room}],        // 一条都没匹配上的动作
     *   summary: {total, matched, missing}
     * }
     */
    Map<String, Object> previewApply(Long templateId, Long projectId);
}
