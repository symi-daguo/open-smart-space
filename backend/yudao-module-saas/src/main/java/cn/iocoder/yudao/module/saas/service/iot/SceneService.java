/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePreviewReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;

/**
 * 场景模板 Service
 *
 * 除了 CRUD，它还承担「场景动作 → 实际下发内容」的唯一一处变量替换逻辑：
 * 预览和下发都走 {@link #preview}，保证「看到的就是发出去的」。
 */
public interface SceneService {

    /**
     * 创建场景（落库为草稿）
     *
     * @return 场景编号
     */
    Long createScene(SceneSaveReqVO createReqVO);

    /** 修改场景（不改状态） */
    void updateScene(SceneSaveReqVO updateReqVO);

    /** 删除场景（仅草稿可删） */
    void deleteScene(Long id);

    /** 发布场景：草稿/已停用 → 已发布 */
    void publishScene(Long id);

    /** 停用场景：已发布 → 已停用 */
    void disableScene(Long id);

    /** 获得场景，不存在时抛业务异常 */
    SceneDO getScene(Long id);

    /** 分页查询场景 */
    PageResult<SceneDO> getScenePage(ScenePageReqVO pageReqVO);

    /**
     * 预览：把变量替换后的实际下发内容返回，不执行、不落库
     *
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 变量缺失时
     */
    SceneRespVO preview(ScenePreviewReqVO reqVO);

    /** 场景统计：各分类数量 + 近 7 天下发成败 */
    SceneRespVO.StatisticsRespVO getStatistics();

    /** DO → VO（含 actionCount） */
    SceneRespVO buildRespVO(SceneDO scene);

    /** 补充 actionCount（列表场景，BeanUtils 拷不出来那种派生字段） */
    void fillActionCount(SceneRespVO respVO);

    /**
     * 校验场景可以下发（存在 + 已发布），供 DispatchService 用
     *
     * @return 场景 DO
     */
    SceneDO validateSceneDispatchable(Long sceneId);

}
