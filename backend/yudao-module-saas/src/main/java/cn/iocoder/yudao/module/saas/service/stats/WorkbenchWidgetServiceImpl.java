/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchWidgetRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchWidgetSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stats.WorkbenchWidgetDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchWidgetMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class WorkbenchWidgetServiceImpl implements WorkbenchWidgetService {

    @Resource
    private WorkbenchWidgetMapper workbenchWidgetMapper;

    @Override
    public List<WorkbenchWidgetRespVO> getWidgetList() {
        return BeanUtils.toBean(workbenchWidgetMapper.selectListAll(), WorkbenchWidgetRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveWidgets(WorkbenchWidgetSaveReqVO reqVO) {
        List<WorkbenchWidgetDO> rows = workbenchWidgetMapper.selectListAll();
        Set<String> known = rows.stream().map(WorkbenchWidgetDO::getWidgetKey).collect(Collectors.toSet());

        // 只更新已登记的卡片：提交里出现清单外的 key 说明前后端漂移了（多半是前端发了版、
        // 数据库没跟着插行）。静默忽略会让「明明保存了却不显示」极难排查，所以打 warn。
        for (WorkbenchWidgetSaveReqVO.Item item : reqVO.getWidgets()) {
            if (!known.contains(item.getWidgetKey())) {
                log.warn("[saveWidgets][卡片 {} 不在配置表里，已忽略；请先补 workbench-widget-schema.sql]", item.getWidgetKey());
                continue;
            }
            WorkbenchWidgetDO update = new WorkbenchWidgetDO();
            update.setEnabled(item.getEnabled());
            update.setSort(item.getSort());
            workbenchWidgetMapper.update(update, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<WorkbenchWidgetDO>()
                    .eq(WorkbenchWidgetDO::getWidgetKey, item.getWidgetKey()));
        }
    }
}
