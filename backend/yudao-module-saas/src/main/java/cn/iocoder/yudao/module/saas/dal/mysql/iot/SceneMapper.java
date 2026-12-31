/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SceneMapper extends BaseMapperX<SceneDO> {

    default PageResult<SceneDO> selectPage(ScenePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SceneDO>()
                .likeIfPresent(SceneDO::getName, reqVO.getName())
                .eqIfPresent(SceneDO::getCategory, reqVO.getCategory())
                .eqIfPresent(SceneDO::getStatus, reqVO.getStatus())
                .orderByDesc(SceneDO::getId));
    }

    /**
     * 按名称查一条（同租户内 name 有唯一索引，正常只会有一条）
     *
     * 用 selectList + LIMIT 1 而不是 selectOne：selectOne 在查到多条时直接抛异常，
     * 而这里要的是「有没有重名」这个布尔判断，不该因为历史脏数据把接口打挂。
     *
     * @param id 修改场景时传自己的 id，把自身排除掉（否则改自己的备注也会被判定重名）
     */
    default SceneDO selectByName(String name, Long id) {
        List<SceneDO> list = selectList(new LambdaQueryWrapperX<SceneDO>()
                .eq(SceneDO::getName, name)
                .neIfPresent(SceneDO::getId, id)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 统计用：只取分类列，避免把 definition 这种大 jsonb 拉回来 */
    default List<SceneDO> selectListForStatistics() {
        return selectList(new LambdaQueryWrapperX<SceneDO>()
                .select(SceneDO::getCategory, SceneDO::getStatus));
    }

    // ==================== 自动触发 ====================

    /**
     * 定时任务扫描用：已发布 + 有触发条件的场景
     *
     * 只查 status=1：草稿/已停用的场景即使配了触发条件也不该自动下发
     * （停用是「这个场景暂时不要用」的显式表达，自动触发同样要遵守）。
     *
     * 租户条件由拦截器自动拼，这里不要手写 tenant_id。
     */
    default List<SceneDO> selectListTriggerable() {
        return selectList(new LambdaQueryWrapperX<SceneDO>()
                .eq(SceneDO::getStatus, 1)
                .isNotNull(SceneDO::getTrigger));
    }

    /**
     * 抢占一次触发机会（冷却 + 多实例互斥）
     *
     * SQL 语义：只有「从没触发过」或「上次触发时间已经过了冷却期」才把 last_fire_time 写成 now()。
     * 返回 1 = 抢到，本次应该真的下发；返回 0 = 冷却中或已被别的进程抢走，直接跳过。
     *
     * 为什么不先 select 再 update：
     *   两台机器同时扫到这同一个场景时，先查后写会让两边都通过检查，各发一次命令
     *   （灯被开两次、窗帘被拉两次，业主能看见）。带条件的 UPDATE 在数据库层加行锁，
     *   只有第一个执行的影响行数是 1 —— 这是本项目里唯一不需要引入分布式锁的互斥手段。
     *
     * 注意：抢占成功之后下发失败，冷却时间照样被消耗掉。
     * 这是刻意的取舍：宁可晚一个冷却周期再试，也不要在 HA 掉线时每 30 秒重发一次。
     *
     * @param sceneId        场景编号
     * @param now            本次触发时间
     * @param cooldownBefore 冷却边界 = now - cooldownSeconds，last_fire_time 早于它才允许再次触发
     */
    default int claimTrigger(Long sceneId, LocalDateTime now, LocalDateTime cooldownBefore) {
        SceneDO updateObj = new SceneDO();
        updateObj.setLastFireTime(now);
        return update(updateObj, new LambdaUpdateWrapper<SceneDO>()
                .eq(SceneDO::getId, sceneId)
                .and(w -> w.isNull(SceneDO::getLastFireTime).or().le(SceneDO::getLastFireTime, cooldownBefore)));
    }

}
